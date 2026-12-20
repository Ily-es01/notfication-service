# Notification Service (`notification-service`)

Microservice **Spring Boot** de gestion des **e-mails** et **notifications en temps réel dans l'application** pour la plateforme **Gestion de la scolarité — ENIAD**.

Il consomme les événements métier depuis **Apache Kafka** de manière **idempotente**, enrichit les destinataires via **OpenFeign + Resilience4j**, persiste l'historique et les préférences dans **MySQL** (migrations **Flyway**), envoie des e-mails HTML en français avec **Thymeleaf + JavaMailSender (MailHog)** avec politique de **relance automatique (`1`, `5`, `15 min` puis `ECHEC`)**, pousse les alertes en direct via **WebSocket STOMP**, et expose une API REST sécurisée par **OAuth2 / JWT Keycloak** au format **ProblemDetail (RFC 7807)**.

---

## Sommaire

- [Architecture et flux](#architecture-et-flux)
- [Stack technique](#stack-technique)
- [Événements Kafka pris en charge (9 topics)](#événements-kafka-pris-en-charge-9-topics)
- [API REST et WebSocket STOMP](#api-rest-et-websocket-stomp)
- [Fiabilité : idempotence, relances et résilience](#fiabilité--idempotence-relances-et-résilience)
- [Base de données et migrations Flyway](#base-de-données-et-migrations-flyway)
- [Configuration et variables d'environnement](#configuration-et-variables-denvironnement)
- [Lancer le projet en local](#lancer-le-projet-en-local)
- [Tests automatisés](#tests-automatisés)
- [Docker](#docker)
- [Structure du projet](#structure-du-projet)
- [Suivi des tâches et jalons](#suivi-des-tâches-et-jalons)

---

## Architecture et flux

```mermaid
flowchart LR
    K["Apache Kafka\n(9 topics)"] --> C["NotificationEventConsumer"]
    C --> P["IdempotentEventProcessor\n(evenement_traite UNIQUE)"]
    P -->|déjà traité| IGN["Ignoré"]
    P -->|nouvel événement| D["NotificationEventDispatcher"]
    D --> R["DestinataireResolver\n(AnnuaireService / Feign + Resilience4j)"]
    D --> DB[("MySQL\nnotification_db")]
    D -->|afterCommit| E["EnvoiNotificationService\n(PROPAGATION_REQUIRES_NEW)"]
    E -->|IN_APP| WS["WebSocket STOMP\n/user/queue/notifications"]
    E -->|EMAIL| M["EmailService + Thymeleaf\n(MailHog SMTP)"]
    M -->|Succès| OK["ENVOYEE"]
    M -->|Échec SMTP| POL["PolitiqueRelance\n1 min → 5 min → 15 min"]
    POL -->|Tentatives 1 à 3| SCH["RelanceNotificationScheduler\n(@Scheduled)"]
    SCH --> E
    POL -->|Tentative 4| KO["ECHEC\n(GET /api/notifications/echecs)"]
    FRONT["Front-end / API Gateway"] --> API["NotificationController\n(JWT Keycloak)"]
    API --> DB
```

---

## Stack technique

| Catégorie | Technologie |
|---|---|
| Langage & Framework | Java 25, Spring Boot `4.2.0` |
| Cloud & Découverte | Spring Cloud `2026.0.0`, Eureka Client, Config Server, OpenFeign |
| Résilience | Resilience4j `2.4.0` (`@Retry`, `@CircuitBreaker`) |
| Messagerie | Apache Kafka (`spring-boot-starter-kafka`) |
| Persistance | Spring Data JPA / Hibernate, MySQL, Flyway |
| Sécurité | Spring Security, OAuth2 Resource Server (JWT Keycloak), OAuth2 Client (`client_credentials`) |
| Temps réel | WebSocket STOMP (`/ws`, `/user/queue/notifications`) |
| E-mails | JavaMailSender, Thymeleaf (templates HTML en français), MailHog (dev) |
| Documentation & Supervision | springdoc-openapi `3.2.1` (Swagger UI), Spring Boot Actuator (`/actuator/health`) |
| Tests | JUnit 5, Mockito, MockMvc, H2 (mode MySQL), `@EmbeddedKafka`, GreenMail, Awaitility |
| Conteneurisation | Docker multi-stage (`eclipse-temurin:25-jdk` / `25-jre`), Docker Compose |

---

## Événements Kafka pris en charge (9 topics)

Chaque message Kafka respecte l'enveloppe commune **`EventEnvelope`** :

```json
{
  "eventId": "evt-12345",
  "eventType": "ReclamationDeposee",
  "occurredAt": "2026-12-20T10:00:00Z",
  "payload": {
    "elementId": "elem-42"
  }
}
```

> **Confidentialité :** aucune note n'apparaît dans le texte d'un e-mail ; l'utilisateur est toujours redirigé vers l'application via un lien relatif préfixé par `APP_URL`.

| Événement (`eventType`) | Topic Kafka | Destinataire | Canaux | Lien |
|---|---|---|---|---|
| `DecisionAdmission` | `decision-admission` | Candidat (e-mail du payload) | `EMAIL` | `/admission/mon-dossier` |
| `FiliereAffectee` | `filiere-affectee` | Étudiant (`inscription-service`) | `EMAIL`, `IN_APP` | `/inscription/ma-filiere` |
| `ResultatsPublies` (`PROVISOIRE`) | `resultats-publies` | Étudiants du PV | `EMAIL`, `IN_APP` | `/notes` |
| `ResultatsPublies` (`DEFINITIF`) | `resultats-publies` | Étudiants du PV | `IN_APP` | `/notes` |
| `ReclamationDeposee` | `reclamation-deposee` | Enseignant responsable (`referentiel-service`) | `EMAIL`, `IN_APP` | `/reclamations/a-traiter` |
| `ReclamationAcceptee` | `reclamation-acceptee` | Étudiant | `EMAIL`, `IN_APP` | `/reclamations/mes-reclamations` |
| `ReclamationRejetee` | `reclamation-rejetee` | Étudiant | `EMAIL`, `IN_APP` | `/reclamations/mes-reclamations` |
| `NoteModifiee` | `note-modifiee` | Étudiant | `IN_APP` | `/notes` |
| `RedoublantsArretes` | `redoublants-arretes` | Étudiants de la liste | `EMAIL`, `IN_APP` | `/notes/modules-a-repasser` |
| `AlerteEchecS9` | `alerte-echec-s9` | Coordonnateur de filière (`referentiel-service`) | `EMAIL`, `IN_APP` | `/filieres/alerte-echec-s9` |

---

## API REST et WebSocket STOMP

Contrat OpenAPI complet : [`src/main/java/com/notification/contracts/openapi.yaml`](src/main/java/com/notification/contracts/openapi.yaml).

### Endpoints REST (préfixe `/api/notifications`)

Tous les endpoints REST nécessitent un jeton **`Authorization: Bearer <JWT Keycloak>`**. Le claim `sub` identifie le `destinataireId`.

| Méthode | Endpoint | Rôle requis | Description | Réponses |
|---|---|---|---|---|
| `GET` | `/api/notifications/moi?nonLues=false&page=0&size=20` | Authentifié | Liste paginée de mes notifications (plus récentes d'abord) | `200`, `401` |
| `GET` | `/api/notifications/moi/compteur` | Authentifié | Nombre de notifications non lues | `200`, `401` |
| `PATCH` | `/api/notifications/{id}/lue` | Propriétaire | Marque une de mes notifications comme lue | `204`, `400`, `401`, `403`, `404` |
| `PATCH` | `/api/notifications/moi/toutes-lues` | Authentifié | Marque toutes mes notifications comme lues | `204`, `401` |
| `PUT` | `/api/notifications/moi/preferences` | Authentifié | Active/désactive les e-mails (`{"emailActif": false}`) | `200`, `400`, `401` |
| `GET` | `/api/notifications/echecs?page=0&size=20` | `ROLE_SCOLARITE` | Liste paginée des e-mails en statut `ECHEC` | `200`, `401`, `403` |

Les erreurs HTTP (`400`, `401`, `403`, `404`) sont retournées au format **RFC 7807 (`application/problem+json`)** avec un champ `code` métier (`REQUETE_INVALIDE`, `NON_AUTHENTIFIE`, `ACCES_REFUSE`, `NOTIFICATION_INTROUVABLE`).

### Endpoints publics
- `GET /actuator/health` (et probes)
- `GET /swagger-ui.html`, `GET /v3/api-docs/**`

### WebSocket STOMP
- **Endpoint de connexion :** `/ws`
- **Authentification :** en-tête STOMP `Authorization: Bearer <JWT Keycloak>` vérifié lors du `CONNECT` par `JwtChannelInterceptor`.
- **File personnelle :** `/user/queue/notifications` (toute autre destination d'abonnement est refusée).

---

## Fiabilité : idempotence, relances et résilience

### 1. Idempotence Kafka (A2)
- Vérification préalable via `evenement_traite.existsByEventId(eventId)`.
- Contrainte SQL **`UNIQUE (event_id)`** (`uk_evenement_traite_event_id`) + `saveAndFlush` dans la même transaction que la persistance des notifications.
- En cas de doublon concurrent, `DataIntegrityViolationException` est interceptée proprement : **1 seul événement = 1 seule notification par canal**.
- Les JSON malformés (`JacksonException`) sont journalisés et ignorés sans bloquer la partition.

### 2. Politique de relance des e-mails (A6)
Les envois effectifs sont exécutés dans `TransactionSynchronization.afterCommit()` avec **`PROPAGATION_REQUIRES_NEW`** afin qu'une panne SMTP ne provoque jamais le rollback de l'idempotence ni de la notification `IN_APP`.

| Tentative | Résultat | `statut_envoi` | `prochaine_tentative` |
|---|---|---|---|
| 1 (initiale) | Échec SMTP | `EN_ATTENTE` | `t₀ + 1 min` |
| 2 (relance 1) | Échec SMTP | `EN_ATTENTE` | `t₁ + 5 min` |
| 3 (relance 2) | Échec SMTP | `EN_ATTENTE` | `t₂ + 15 min` |
| 4 (relance 3) | Échec SMTP | **`ECHEC`** | `null` (visible sur `/echecs`) |
| N'importe quelle tentative | Succès | **`ENVOYEE`** | `null` (`date_envoi` renseignée) |

Le planificateur `RelanceNotificationScheduler` (`@Scheduled`) traite les e-mails dus par lots bornés (`notification.retry.taille-lot=50`) dans un `try/catch` indépendant par notification : **un échec ne bloque jamais les autres notifications**.

### 3. Clients Feign & Resilience4j (A4)
- `InscriptionClient` et `ReferentielClient` (découverte Eureka ou URL directe via `INSCRIPTION_URL` / `REFERENTIEL_URL`, pratique avec WireMock).
- `@Retry` (3 tentatives, backoff exponentiel `500 ms` × `2`) et `@CircuitBreaker` par service.
- Les erreurs `404` retournent `Optional.empty()` sans ouvrir le disjoncteur.
- Authentification inter-services Keycloak (`client_credentials`) activable via `FEIGN_AUTH_ENABLED=true`.

---

## Base de données et migrations Flyway

| Migration | Description |
|---|---|
| `V1__creer_table_notification.sql` | Table `notification`, contraintes `CHECK` (`canal`, `statut_envoi`) et index |
| `V2__creer_table_preference_notification.sql` | Table `preference_notification` (`destinataire_id`, `email_actif`) |
| `V3__creer_table_evenement_traite.sql` | Table `evenement_traite` avec contrainte `UNIQUE (event_id)` |
| `V4__ajouter_prochaine_tentative.sql` | Colonnes `prochaine_tentative`, `derniere_erreur` et index `idx_notification_relance` |

---

## Configuration et variables d'environnement

| Variable | Défaut | Rôle |
|---|---|---|
| `SERVER_PORT` | `8087` | Port HTTP du service |
| `DB_HOST` / `DB_PORT` / `DB_NAME` | `localhost` / `3306` / `notification_db` | Base MySQL |
| `DB_USERNAME` / `DB_PASSWORD` | `root` / *(obligatoire hors profil `local`)* | Identifiants MySQL |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | Broker Kafka |
| `MAIL_HOST` / `MAIL_PORT` | `localhost` / `1025` | Serveur SMTP (MailHog en dev) |
| `MAIL_FROM` | `no-reply@eniad.test` | Adresse expéditeur |
| `APP_URL` | `http://localhost:4200` | URL de base des liens dans les e-mails |
| `KEYCLOAK_ISSUER_URI` | `http://localhost:8180/realms/eniad` | Émetteur JWT Keycloak |
| `EUREKA_URL` | `http://localhost:8761/eureka` | Serveur Eureka |
| `CONFIG_SERVER_URL` | `http://localhost:8888` | Spring Cloud Config Server |
| `INSCRIPTION_URL` / `REFERENTIEL_URL` | *(vide = Eureka)* | Surcharge directe (ex. WireMock) |
| `FEIGN_AUTH_ENABLED` | `false` | Active le jeton `client_credentials` sur Feign |
| `RETRY_DELAIS_MINUTES` | `1,5,15` | Délais de relance e-mail (en minutes) |
| `RETRY_INTERVALLE_MS` | `30000` | Fréquence du scheduler `@Scheduled` |
| `RETRY_TAILLE_LOT` | `50` | Taille maximale d'un lot de relance |

---

## Lancer le projet en local

### 1. Démarrer Kafka et MailHog
```powershell
docker compose -f docker-compose.dev.yml up -d
```
- **Kafka :** `localhost:9092`
- **MailHog SMTP :** `localhost:1025`
- **Interface web MailHog :** http://localhost:8025

### 2. Lancer le service avec le profil `local` (sans Eureka ni Config Server)
```powershell
$env:DB_PASSWORD="votre_mot_de_passe_mysql"
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
```
- **Health :** http://localhost:8087/actuator/health
- **Swagger UI :** http://localhost:8087/swagger-ui.html

### 3. Tester manuellement un événement Kafka (et l'idempotence)
```powershell
docker exec -i kafka /opt/kafka/bin/kafka-console-producer.sh --bootstrap-server localhost:9092 --topic decision-admission
```
Envoyez **deux fois** ce message :
```json
{"eventId":"demo-001","eventType":"DecisionAdmission","occurredAt":"2026-12-20T22:00:00Z","payload":{"candidatId":"cand-1","email":"test@eniad.test"}}
```
Résultat attendu : **1 seul e-mail** dans MailHog, **1 ligne** dans `evenement_traite`, **1 ligne** `ENVOYEE` dans `notification`.

Pour arrêter l'environnement Docker :
```powershell
docker compose -f docker-compose.dev.yml down
```

---

## Tests automatisés

La suite complète fonctionne **sans aucun service externe** (H2 en mode MySQL, `@EmbeddedKafka`, `GreenMail`, `Awaitility`, `MockMvc`).

```powershell
# Lancer tous les tests (unitaires + intégration)
.\mvnw.cmd test

# Lancer uniquement les tests du pipeline et des relances (A6 / A7)
.\mvnw.cmd test -Dtest="PolitiqueRelanceTest,EnvoiNotificationServiceTest,RelanceNotificationSchedulerTest,PipelineNotificationIntegrationTest"
```

| Classe de test | Périmètre | Nb de tests |
|---|---|---:|
| `NotificationServiceApplicationTests` | Chargement du contexte Spring Boot (profil `test`) | 1 |
| `MessageNotificationTest` | Correspondance des 9 événements (A3) | 8 |
| `PolitiqueRelanceTest` | Transitions `1 → 5 → 15 min → ECHEC` et troncature erreur (A6) | 4 |
| `EnvoiNotificationServiceTest` | Envoi e-mail, échec SMTP replanifié, push `IN_APP` (A6) | 3 |
| `RelanceNotificationSchedulerTest` | Isolation des échecs entre notifications (A6) | 2 |
| `PipelineNotificationIntegrationTest` | Doublon Kafka, SMTP arrêté → `ECHEC`, opt-out e-mail (A7) | 3 |
| `NotificationControllerTest` | Endpoints REST et erreurs `ProblemDetail` (B3, B4, B7a) | 11 |
| `SecuriteRestTest` | Chaîne de filtres JWT et contrôle `ROLE_SCOLARITE` (B2, B7b) | 9 |
| `KeycloakJwtConverterTest` | Extraction du `sub` et des rôles `realm_access` (B2) | 3 |
| `UtilisateurCourantJwtTest` | Lecture de l'utilisateur courant (B2) | 4 |
| `JwtChannelInterceptorTest` | Vérification JWT au `CONNECT` et `SUBSCRIBE` STOMP (B5, B7b) | 6 |
| `NotificationPushServiceTest` | Envoi sur `/user/queue/notifications` (B5, B7b) | 2 |
| **Total** | **`BUILD SUCCESS` — 0 échec, 0 erreur** | **56** |

---

## Docker

```powershell
docker build -t notification-service .
docker run --rm -p 8087:8087 notification-service
```

L'image finale utilise `eclipse-temurin:25-jre`, s'exécute sous l'utilisateur non-root `spring`, expose le port `8087` et active par défaut `SPRING_PROFILES_ACTIVE=docker`.

---

## Structure du projet

```text
src/
├── main/
│   ├── java/com/notification/
│   │   ├── client/                 # Clients Feign (inscription, referentiel), AnnuaireService, Resilience4j, OAuth2 client_credentials
│   │   ├── common/                 # Exceptions métier, GestionnaireErreurs (ProblemDetail RFC 7807), PageDto
│   │   ├── config/                 # WebSocketConfig, SmokeTestRunner
│   │   ├── contracts/              # openapi.yaml
│   │   ├── email/                  # EmailDto, EmailService, EmailTemplateService, EnvoiEmailException
│   │   ├── messaging/
│   │   │   ├── consumer/           # NotificationEventConsumer, IdempotentEventProcessor
│   │   │   ├── event/              # EventEnvelope, DestinataireCible, MessageNotification
│   │   │   └── handler/            # EventHandler, DestinataireResolver, NotificationEventDispatcher, NotificationEventHandlersConfig
│   │   ├── notification/           # Controller, Service, PolitiqueRelance, EnvoiNotificationService, RelanceNotificationScheduler, Entités, Repositories, DTOs, Mapper
│   │   ├── security/               # SecurityConfig, KeycloakJwtConverter, ProblemDetailSecurityHandlers, UtilisateurCourantJwt
│   │   └── websocket/              # JwtChannelInterceptor, NotificationPushService
│   └── resources/
│       ├── db/migration/           # Migrations Flyway V1 à V4
│       ├── templates/email/        # Templates HTML Thymeleaf en français
│       ├── application.properties
│       ├── application-local.yml
│       └── application-smoke.yml
└── test/
    ├── java/com/notification/      # 12 classes de tests (56 tests)
    └── resources/
        └── application-test.yml    # Configuration H2 + profil test
```

---

## Suivi des tâches et jalons

Source de planification : [Feuille de suivi Google Sheets (`Tâches` / `Résumé`)](https://docs.google.com/spreadsheets/d/1-Ivm4CD9TQRymfn2RboFVsKfVCc6za2u6YtCW1V0QvU/edit?gid=55549425#gid=55549425).


