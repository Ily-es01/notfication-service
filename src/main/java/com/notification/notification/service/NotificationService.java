package com.notification.notification.service;

import com.notification.common.exception.AccesRefuseException;
import com.notification.common.exception.NotificationIntrouvableException;
import com.notification.common.response.PageDto;
import com.notification.notification.dto.CompteurDto;
import com.notification.notification.dto.NotificationDto;
import com.notification.notification.dto.NotificationEchecDto;
import com.notification.notification.dto.PreferencesDto;
import com.notification.notification.entity.Notification;
import com.notification.notification.entity.PreferenceNotification;
import com.notification.notification.enums.StatutEnvoi;
import com.notification.notification.mapper.NotificationMapper;
import com.notification.notification.repository.NotificationRepository;
import com.notification.notification.repository.PreferenceNotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class NotificationService {

    private static final int TAILLE_PAR_DEFAUT = 20;
    private static final int TAILLE_MAX = 100;

    private final NotificationRepository notificationRepository;
    private final PreferenceNotificationRepository preferenceRepository;
    private final NotificationMapper mapper;

    /** GET /moi : mes notifications, toutes ou seulement les non lues. */
    public PageDto<NotificationDto> mesNotifications(String destinataireId, boolean nonLues, int page, int size) {
        Pageable pageable = pagination(page, size);
        Page<Notification> resultat = nonLues
                ? notificationRepository.findByDestinataireIdAndLueFalseOrderByDateCreationDesc(destinataireId, pageable)
                : notificationRepository.findByDestinataireIdOrderByDateCreationDesc(destinataireId, pageable);
        return PageDto.de(resultat.map(mapper::versDto));
    }

    /** GET /moi/compteur. */
    public CompteurDto compteur(String destinataireId) {
        return new CompteurDto(notificationRepository.countByDestinataireIdAndLueFalse(destinataireId));
    }

    /** PATCH /{id}/lue : 404 si elle n'existe pas, 403 si elle appartient à quelqu'un d'autre. */
    @Transactional
    public void marquerLue(Long id, String destinataireId) {
        Notification notification = notificationRepository.findById(id)
                .orElseThrow(() -> new NotificationIntrouvableException(id));
        if (!notification.getDestinataireId().equals(destinataireId)) {
            throw new AccesRefuseException("Cette notification appartient à un autre utilisateur.");
        }
        notification.setLue(true);
    }

    /** PATCH /moi/toutes-lues. */
    @Transactional
    public void marquerToutesLues(String destinataireId) {
        notificationRepository.marquerToutesLues(destinataireId);
    }

    /** PUT /moi/preferences : crée la ligne si l'utilisateur n'en a pas encore. */
    @Transactional
    public PreferencesDto modifierPreferences(String destinataireId, PreferencesDto preferences) {
        PreferenceNotification preference = preferenceRepository.findById(destinataireId)
                .orElseGet(() -> PreferenceNotification.builder().destinataireId(destinataireId).build());
        preference.setEmailActif(preferences.emailActif());
        preferenceRepository.save(preference);
        return new PreferencesDto(preference.isEmailActif());
    }

    /** GET /echecs : les e-mails dont l'envoi a définitivement échoué (le contrôle du rôle est fait par le contrôleur). */
    public PageDto<NotificationEchecDto> emailsEnEchec(int page, int size) {
        Page<Notification> resultat = notificationRepository
                .findByStatutEnvoiOrderByDateCreationDesc(StatutEnvoi.ECHEC, pagination(page, size));
        return PageDto.de(resultat.map(mapper::versEchecDto));
    }

    /** page négative → 0 ; taille absente ou invalide → 20 ; au plus 100. */
    static Pageable pagination(int page, int size) {
        int taille = size < 1 ? TAILLE_PAR_DEFAUT : Math.min(size, TAILLE_MAX);
        return PageRequest.of(Math.max(page, 0), taille);
    }
}