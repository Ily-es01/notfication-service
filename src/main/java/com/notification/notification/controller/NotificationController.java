package com.notification.notification.controller;

import com.notification.common.exception.AccesRefuseException;
import com.notification.common.response.PageDto;
import com.notification.notification.dto.CompteurDto;
import com.notification.notification.dto.NotificationDto;
import com.notification.notification.dto.NotificationEchecDto;
import com.notification.notification.dto.PreferencesDto;
import com.notification.notification.service.NotificationService;
import com.notification.security.UtilisateurCourant;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private static final String ROLE_SCOLARITE = "SCOLARITE";

    private final NotificationService service;
    private final UtilisateurCourant utilisateur;

    /** GET /api/notifications/moi?nonLues=&page=&size= */
    @GetMapping("/moi")
    public PageDto<NotificationDto> mesNotifications(
            @RequestParam(defaultValue = "false") boolean nonLues,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.mesNotifications(utilisateur.id(), nonLues, page, size);
    }

    /** GET /api/notifications/moi/compteur */
    @GetMapping("/moi/compteur")
    public CompteurDto compteur() {
        return service.compteur(utilisateur.id());
    }

    /** PATCH /api/notifications/{id}/lue → 204 sans corps */
    @PatchMapping("/{id}/lue")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void marquerLue(@PathVariable Long id) {
        service.marquerLue(id, utilisateur.id());
    }

    /** PATCH /api/notifications/moi/toutes-lues → 204 sans corps */
    @PatchMapping("/moi/toutes-lues")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void marquerToutesLues() {
        service.marquerToutesLues(utilisateur.id());
    }

    /** PUT /api/notifications/moi/preferences  corps : {"emailActif": false} */
    @PutMapping("/moi/preferences")
    public PreferencesDto modifierPreferences(@Valid @RequestBody PreferencesDto preferences) {
        return service.modifierPreferences(utilisateur.id(), preferences);
    }

    /** GET /api/notifications/echecs?page=&size= : réservé à la scolarité. */
    @GetMapping("/echecs")
    public PageDto<NotificationEchecDto> emailsEnEchec(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        utilisateur.id(); // 401 si personne n'est connecté
        if (!utilisateur.aLeRole(ROLE_SCOLARITE)) {
            throw new AccesRefuseException("Cette liste est réservée au rôle SCOLARITE.");
        }
        return service.emailsEnEchec(page, size);
    }
}