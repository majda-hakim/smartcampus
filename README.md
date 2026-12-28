# <div align="center">SmartCampus</div>

<div align="center">

**Plateforme moderne de gestion et de réservation des espaces du campus**

[![Java](https://img.shields.io/badge/Java-21-orange.svg)](https://www.oracle.com/java/)
[![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.5.0-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![React](https://img.shields.io/badge/React-18-61DAFB.svg)](https://react.dev/)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-336791.svg)](https://www.postgresql.org/)
[![Docker](https://img.shields.io/badge/Docker-Compose-2496ED.svg)](https://www.docker.com/)
[![Kubernetes](https://img.shields.io/badge/Kubernetes-Ready-326CE5.svg)](https://kubernetes.io/)

Projet DevOps — ENSA Khouribga

</div>

---

## À propos

**SmartCampus** est une application full-stack destinée à centraliser la réservation des installations universitaires : salles de cours, laboratoires, amphithéâtres, espaces de conférence et salles collaboratives.

L'application distingue trois profils :

- **Étudiant** : consulter les salles, vérifier la disponibilité et gérer ses réservations.
- **Professeur** : réserver des infrastructures pour les cours, TP et événements pédagogiques.
- **Administrateur** : approuver ou rejeter les demandes, gérer les salles et les comptes, programmer les fermetures et consulter les statistiques.

Le backend suit une architecture MVC et expose une API REST sécurisée. Le frontend React offre une interface responsive avec thèmes clair/sombre et calendrier de disponibilité.

---

## Fonctionnalités

- 🔐 Authentification JWT, verrouillage temporaire après 3 échecs et rôles protégés
- 👥 Comptes étudiant, enseignant et administrateur; l'inscription publique ne peut créer qu'un étudiant
- 🏫 Catalogue avec recherche par nom, bâtiment, équipements, capacité et disponibilité réelle
- 🧑‍🎓 Filières et groupes ENSA Khouribga liés aux étudiants et à leurs réservations
- 🧪 Laboratoires officiels LIPIM et LASTI, rattachés à plusieurs départements et soumis à validation administrative
- 📅 Créneaux disponibles affichés par tranche de 30 minutes
- 🗓️ Vue hebdomadaire des disponibilités
- 🔒 Détection des conflits pour éviter les doubles réservations
- ✅ Workflow de validation des réservations
- 🔁 Réservations hebdomadaires récurrentes (traitement atomique de toutes les occurrences)
- 🎓 Priorité de réservation selon le rôle authentifié : enseignant (niveau 2), étudiant (niveau 1)
- ⚖️ Arbitrage administratif des conflits avec déplacement justifié vers une salle alternative et notifications
- 🛠️ Fermetures ponctuelles d'une salle ou de tout le campus
- ❌ Annulation, modification et consultation de l'historique
- 📊 Tableau de bord adapté au rôle connecté
- 🛠️ Gestion administrative des salles, comptes et réservations
- 📊 Statistiques d'occupation, filtres par période/salle/bâtiment et exports CSV/PDF
- 🗓️ Planning administratif global et export personnel au format iCalendar (ICS)
- ⏳ Liste d'attente avec priorité par rôle, notification et offre à durée configurable
- 🔔 Notifications dans l'application et préférences e-mail
- 🌐 Interface français/arabe avec direction RTL
- 🌙 Thème clair et sombre
- 🐳 Support Docker Compose et Kubernetes
- 🧪 Tests unitaires et tests d'intégration

---

## Architecture MVC

```text
┌─────────────────────────── Navigateur ───────────────────────────┐
│                                                                  │
│  React 18 + Vite                                                │
│  Pages  ──  Composants  ──  AuthContext  ──  Client Axios        │
│                                  │                               │
└──────────────────────────────────┼───────────────────────────────┘
                                   │ API REST / JSON
                                   ▼
┌─────────────────────── Spring Boot 3.5 / Java 21 ────────────────┐
│                                                                  │
│  Controller  ──►  Service  ──►  Repository  ──►  JPA/Hibernate │
│       │                         │                                │
│       │                    Entités                              │
│       ▼                         ▼                                │
│  DTO / validation          PostgreSQL                             │
│                                                                  │
│  Spring Security + filtre JWT + gestion CORS                     │
└──────────────────────────────────────────────────────────────────┘
```

| Couche | Emplacement | Responsabilité |
|:--|:--|:--|
| **Modèle** | `src/main/java/ma/ensa/entity/` | Entités JPA `User`, `Facility`, `Booking`, `FacilityClosure` et `UserNotification` |
| **Accès aux données** | `src/main/java/ma/ensa/repository/` | Repositories Spring Data JPA |
| **Contrôleur** | `src/main/java/ma/ensa/controller/` | Points d'entrée REST et formats HTTP |
| **Service** | `src/main/java/ma/ensa/service/` | Règles métier, réservations et e-mails |
| **Sécurité** | `src/main/java/ma/ensa/security/` | JWT, filtre d'authentification et utilisateurs |
| **DTO** | `src/main/java/ma/ensa/dto/` | Objets d'entrée et de sortie |
| **Vue** | `frontend/src/` | Pages, composants React et contextes |

---

## Structure du projet

```text
smartcampus/
├── src/
│   ├── main/
│   │   ├── java/ma/ensa/
│   │   │   ├── Application.java
│   │   │   ├── config/               # Sécurité et peuplement des données
│   │   │   ├── controller/           # API REST
│   │   │   ├── dto/                  # Requêtes et réponses
│   │   │   ├── entity/               # Entités JPA
│   │   │   ├── repository/           # Accès PostgreSQL
│   │   │   ├── security/             # JWT et détails utilisateur
│   │   │   └── service/              # Logique métier
│   │   └── resources/
│   │       └── application.properties
│   └── test/java/                    # Tests unitaires et d'intégration
├── frontend/
│   ├── src/
│   │   ├── components/
│   │   ├── context/
│   │   ├── pages/
│   │   ├── App.jsx
│   │   └── main.jsx
│   ├── package.json
│   └── vite.config.js
│   ├── Dockerfile
│   └── nginx.conf.template
├── k8s/
│   ├── configmap.yaml
│   ├── frontend.yaml
│   ├── postgres.yaml
│   ├── deployment.yaml
│   └── service.yaml
├── compose.yaml
├── Dockerfile
└── pom.xml
```

---

## Technologies

| Élément | Technologie |
|:--|:--|
| Langage backend | Java 21 |
| Framework backend | Spring Boot 3.5 |
| Sécurité | Spring Security + JJWT 0.12 |
| Persistence | Spring Data JPA / Hibernate |
| Base de données | PostgreSQL |
| Build backend | Maven |
| Tests | JUnit 5, Spring Test |
| Framework frontend | React 18 |
| Routage | React Router 6 |
| Requêtes HTTP | Axios |
| Build frontend | Vite 5 |
| Dates | date-fns |
| Conteneurisation | Docker / Docker Compose |
| Orchestration | Kubernetes |

---

## Démarrage rapide

### Prérequis

- Java 21 ou supérieur
- Maven 3.9 ou supérieur
- PostgreSQL 16 recommandé
- Node.js 18 ou supérieur
- npm
- Docker Desktop / Kubernetes, facultatifs

### 1. Préparer PostgreSQL

```sql
CREATE DATABASE smartcampus;
```

Le modèle est créé ou mis à jour automatiquement grâce à :

```properties
spring.jpa.hibernate.ddl-auto=update
```

### 2. Configurer le backend

Les paramètres principaux peuvent être fournis par des variables d'environnement :

| Variable | Valeur locale par défaut | Description |
|:--|:--|:--|
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://localhost:5432/smartcampus` | URL JDBC |
| `SPRING_DATASOURCE_USERNAME` | `postgres` | Utilisateur PostgreSQL |
| `SPRING_DATASOURCE_PASSWORD` | — | Mot de passe PostgreSQL |
| `JWT_SECRET` | Généré en développement uniquement | Secret stable de signature JWT (obligatoire en production) |
| `JWT_EXPIRATION_MS` | `86400000` | Durée de validité du token |
| `ADMIN_SECRET` | Vide | Secret requis pour créer un administrateur |
| `FRONTEND_URL` | `http://localhost:5173` | Origine autorisée par CORS |
| `APP_SEED_ENABLED` | `false` | Active les données de démonstration |
| `APP_SEED_ADMIN_PASSWORD` | — | Mot de passe de démonstration (administrateur) |
| `APP_SEED_TEACHER_KARIM_PASSWORD` | — | Mot de passe de démonstration (enseignant) |
| `APP_SEED_TEACHER_SALMA_PASSWORD` | — | Mot de passe de démonstration (enseignante) |
| `APP_SEED_STUDENT_AMAL_PASSWORD` | — | Mot de passe de démonstration (étudiante) |
| `APP_SEED_STUDENT_YOUSSEF_PASSWORD` | — | Mot de passe de démonstration (étudiant) |
| `MAIL_ENABLED` | `false` | Active les notifications e-mail |
| `MAIL_HOST` | — | Serveur SMTP |
| `MAIL_PORT` | `587` | Port SMTP |
| `MAIL_USERNAME` | — | Utilisateur SMTP |
| `MAIL_PASSWORD` | — | Mot de passe SMTP |
| `MAIL_FROM` | `no-reply@smartcampus.local` | Adresse expéditrice |

Exemple PowerShell :

```powershell
$env:SPRING_DATASOURCE_PASSWORD = "votre_mot_de_passe"
$env:JWT_SECRET = "une-cle-secrete-d-au-moins-32-caracteres"
```

### 3. Charger les données de démonstration

Activez le peuplement avec `APP_SEED_ENABLED=true` et fournissez un mot de passe distinct par variable d'environnement ci-dessus. Les comptes n'ont aucun mot de passe par défaut. Le mécanisme est idempotent : il ne supprime ni ne modifie les données existantes, hormis la désactivation des quatre anciens laboratoires génériques créés par les versions précédentes du seeder; leurs réservations historiques sont conservées.
Le seeder est désactivé par défaut et exclu du profil `prod`. N'utilisez pas les comptes de démonstration en production.

Sur une base vide, il initialise les filières **Mathématiques et Informatique** (C1, C2, C3, Informatique 1/2), **Génie des Procédés** (E1–E4), **Génie Électrique** (A1–A4) et **Cybersécurité, Réseaux et Télécommunications** (B1–B2). Les 15 codes sont créés comme groupes académiques et comme salles réservables, chacune reliée à son groupe et à son département. Le seeder ajoute aussi :

- **LIPIM** — Laboratoire d'Ingénierie des Procédés, Informatique et Mathématiques, partagé par Mathématiques et Informatique et Génie des Procédés.
- **LASTI** — Laboratoire des Sciences et Techniques pour l'Ingénieur, couvrant Mathématiques et Informatique, Génie Électrique et Cybersécurité, Réseaux et Télécommunications.

Les équipes de recherche sont présentées dans la description de chaque laboratoire. Les deux structures sont réservables avec validation administrative; leur capacité est provisoirement fixée à 30 places et leur emplacement physique reste à confirmer. Le seeder ajoute également des exemples d'amphithéâtre, salle d'étude, terrain sportif, salle de sport et espace polyvalent pour couvrir les types de réservation de l'application. Ces espaces génériques sont signalés « à confirmer »; leurs capacités et emplacements sont indicatifs, et doivent être validés par l'administration. Source des laboratoires : [Laboratoires de l'ENSA Khouribga](https://ensak.usms.ac.ma/ensak/laboratoires/).

Les réservations de démonstration référencent l'étudiant, son groupe et la salle de cours. L'inscription d'un étudiant demande de choisir sa filière et sa classe.

Comptes disponibles :

| Rôle | E-mail | Variable de mot de passe |
|:--|:--|:--|
| Administrateur | `admin@usms.ac.ma` | `APP_SEED_ADMIN_PASSWORD` |
| Professeur | `k.bennani@usms.ac.ma` | `APP_SEED_TEACHER_KARIM_PASSWORD` |
| Professeur | `s.elidrissi@usms.ac.ma` | `APP_SEED_TEACHER_SALMA_PASSWORD` |
| Étudiant | `a.nekhdou@usms.ac.ma` | `APP_SEED_STUDENT_AMAL_PASSWORD` |
| Étudiant | `y.amrani@usms.ac.ma` | `APP_SEED_STUDENT_YOUSSEF_PASSWORD` |

### 4. Lancer l'application

Depuis un premier terminal :

```bash
mvn spring-boot:run
```

Depuis un second terminal :

```bash
cd frontend
npm install
npm run dev
```

Ouvrez :

- Frontend : http://localhost:5173
- API : http://localhost:8080
- Santé : http://localhost:8080/api/health
- Disponibilité avec contrôle de la base : http://localhost:8080/api/health/ready

---

## Référence de l'API

Toutes les réponses JSON utilisent une sérialisation `snake_case`.

### Authentification

| Méthode | Endpoint | Accès | Description |
|:--|:--|:--|:--|
| `POST` | `/api/auth/register` | Public | Inscrire un utilisateur |
| `GET` | `/api/academic-groups` | Public | Lister les filières et groupes pour l'inscription |
| `POST` | `/api/auth/login` | Public | Connexion et retour du JWT |
| `POST` | `/api/auth/logout` | Public | Déconnexion côté application |
| `GET` | `/api/auth/me` | JWT | Profil de l'utilisateur connecté |
| `PUT` | `/api/auth/profile` | JWT | Modifier le profil |
| `GET` | `/api/auth/users` | Admin | Liste des utilisateurs |
| `PATCH` | `/api/auth/users/{id}` | Admin | Modifier le rôle ou l'état du compte |

Pour créer un administrateur, utilisez l'en-tête :

```http
x-admin-secret: VOTRE_ADMIN_SECRET
```

Une inscription étudiante doit fournir `academic_group_id`, obtenu via `/api/academic-groups`.

### Salles

| Méthode | Endpoint | Accès | Description |
|:--|:--|:--|:--|
| `GET` | `/api/facilities` | Public | Liste filtrable des salles, y compris par équipement |
| `GET` | `/api/facilities/{id}` | Public | Détails d'une salle |
| `POST` | `/api/facilities` | Admin | Ajouter une salle |
| `PUT` | `/api/facilities/{id}` | Admin | Modifier une salle |
| `DELETE` | `/api/facilities/{id}` | Admin | Désactiver une salle |
| `PATCH` | `/api/facilities/{id}/activate` | Admin | Réactiver une salle |

Le filtre `includeInactive=true` permet notamment aux administrateurs de consulter les salles désactivées.
La recherche de disponibilités peut combiner `date`, `start_time`, `end_time` et `attendees` avec les filtres de salle existants.
Les réponses de salle contiennent `academic_departments` (liste des départements couverts) et `academic_group` (classe associée, le cas échéant); `academic_department` reste disponible pour compatibilité avec les clients existants.

### Réservations

| Méthode | Endpoint | Accès | Description |
|:--|:--|:--|:--|
| `GET` | `/api/bookings` | JWT | Réservations autorisées pour l'utilisateur |
| `GET` | `/api/bookings/{id}` | JWT | Détail d'une réservation |
| `POST` | `/api/bookings` | JWT | Créer une réservation |
| `PUT` | `/api/bookings/{id}` | JWT/Admin | Modifier ou changer le statut |
| `DELETE` | `/api/bookings/{id}` | JWT | Annuler une réservation |
| `GET` | `/api/bookings/calendar.ics` | JWT | Télécharger ses réservations à venir au format iCalendar |
| `GET` | `/api/bookings/{id}/arbitration-options` | Admin | Consulter les conflits et salles alternatives |
| `POST` | `/api/bookings/{id}/arbitrate` | Admin | Déplacer les réservations étudiantes et traiter la demande enseignante |

`POST /api/bookings` peut également recevoir `recurrence_end_date` pour créer une série hebdomadaire (90 jours maximum). La série est créée intégralement ou refusée intégralement; une série enseignante en conflit avec des réservations étudiantes confirmées attend un arbitrage administratif.

### Liste d'attente, fermetures, notifications et rapports

| Méthode | Endpoint | Accès | Description |
|:--|:--|:--|:--|
| `GET` | `/api/closures` | Public | Liste des fermetures à venir |
| `POST` | `/api/closures` | Admin | Fermer une salle ou tout le campus pour une période |
| `DELETE` | `/api/closures/{id}` | Admin | Supprimer une fermeture |
| `GET` | `/api/waitlist` | JWT | Consulter ses inscriptions et propositions |
| `POST` | `/api/waitlist` | JWT | Rejoindre la file d'attente d'un créneau occupé |
| `POST` | `/api/waitlist/{id}/confirm` | Propriétaire | Confirmer une proposition avant son expiration |
| `DELETE` | `/api/waitlist/{id}` | Propriétaire | Quitter la file ou refuser une proposition |
| `GET` | `/api/notifications` | JWT | Consulter les notifications du compte |
| `PATCH` | `/api/notifications/{id}/read` | JWT | Marquer une notification comme lue |
| `GET` | `/api/admin/analytics?from=…&to=…&facility_id=…&building=…` | Admin | Occupation et tendances filtrées par période, salle et emplacement |
| `GET` | `/api/admin/analytics/csv?from=…&to=…` | Admin | Export CSV des réservations |
| `GET` | `/api/admin/analytics/pdf?from=…&to=…` | Admin | Rapport PDF filtré |

### Disponibilité

| Méthode | Endpoint | Accès | Description |
|:--|:--|:--|:--|
| `GET` | `/api/availability` | Public | Créneaux de 30 minutes |
| `GET` | `/api/availability/week` | Public | Disponibilité hebdomadaire |
| `GET` | `/api/health` | Public | Santé de l'application |
| `GET` | `/api/health/live` | Public | Sonde de vie |
| `GET` | `/api/health/ready` | Public | Disponibilité de l'API et de la base de données |

Exemple :

```http
GET /api/availability?facility_id=1&date=2026-12-08&start_time=08:00&end_time=18:00
Authorization: Bearer <JWT>
```

---

## Règles métier

### Prévention des conflits

Avant toute création ou modification, le backend vérifie les chevauchements de créneaux :

```sql
booking.startTime < endTime
AND booking.endTime > startTime
AND booking.facility = facility
AND booking.status IN (CONFIRMED, PENDING)
```

Une collision entre demandes de priorité égale respecte l'ordre FIFO et retourne une erreur HTTP `409 Conflict`. Une demande enseignante peut remplacer une demande étudiante encore en attente. Une réservation étudiante déjà confirmée n'est jamais déplacée automatiquement : seul un administrateur peut arbitrer le conflit.

### Validation des réservations

- L'heure de début doit précéder l'heure de fin.
- Une réservation dure de 30 minutes à 4 heures, avec des bornes sur demi-heures.
- Les réservations sont autorisées du lundi au samedi, de 08:00 à 20:00.
- Les réservations dans le passé sont interdites.
- Le nombre de participants ne peut dépasser la capacité de la salle.
- Un étudiant peut avoir au plus trois réservations actives à venir; le contrôle est sérialisé en base.
- Les salles désactivées ne peuvent pas être réservées.
- Les fermetures d'une salle ou du campus bloquent les réservations sur toute leur période.
- Une série hebdomadaire (limitée à 90 jours) est traitée en entier; chaque occurrence est validée avant sa création.
- La priorité (enseignant 2, étudiant 1) est calculée à partir du rôle enregistré de l'utilisateur authentifié, jamais d'un niveau envoyé dans la demande.
- Une inscription publique crée uniquement un compte étudiant; l'administrateur attribue les rôles enseignant et administrateur.
- Après trois échecs d'authentification, le compte est verrouillé pendant 15 minutes (configurable avec `AUTH_MAX_FAILED_ATTEMPTS` et `AUTH_LOCK_DURATION`).
- Une salle inactive, fermée ou trop petite est refusée indépendamment de la priorité.
- Lors d'un arbitrage, l'administrateur choisit une salle active, du même type, de capacité suffisante et disponible, et fournit une justification; tous les déplacements de la série sont validés ensemble.

### Workflow d'approbation

1. Une salle avec approbation obligatoire crée une réservation `PENDING`.
2. Un administrateur approuve ou rejette la demande.
3. Le statut devient `CONFIRMED` ou `REJECTED`.
4. Une notification dans l'application est enregistrée ; l'e-mail est envoyé si `MAIL_ENABLED=true` et si l'utilisateur l'a autorisé.

### Liste d'attente

Quand un créneau est occupé, un étudiant ou un enseignant peut s'y inscrire. À la libération, le service propose le créneau à l'enseignant avant l'étudiant, puis applique le FIFO pour les demandes de même rôle. Une proposition doit être confirmée dans le délai `WAITLIST_OFFER_DURATION` (30 minutes par défaut); la disponibilité et le quota sont revérifiés lors de la confirmation. Le traitement périodique est configurable par `WAITLIST_PROCESS_DELAY_MS`.

---

## Docker

Le projet fournit une image backend Java 21 et une image frontend Nginx.

### Construire le JAR et l'image

```bash
mvn clean package
docker build -t smartcampus:1.0 .
docker build -t smartcampus-frontend:1.0 ./frontend
docker run -p 8081:8080 \
  -e SPRING_DATASOURCE_URL=jdbc:postgresql://host.docker.internal:5432/smartcampus \
  -e SPRING_DATASOURCE_USERNAME=postgres \
  -e SPRING_DATASOURCE_PASSWORD=votre_mot_de_passe \
  -e JWT_SECRET=une-cle-secrete-d-au-moins-32-caracteres \
  smartcampus:1.0
```

L'API est ensuite disponible sur http://localhost:8081. Pour l'image frontend, définir `API_UPSTREAM` vers l'API (par exemple `host.docker.internal:8081`).

### Docker Compose

```bash
cp .env.example .env
# Remplacer DB_PASSWORD et JWT_SECRET dans .env avec des valeurs locales privées.
docker compose up -d --build
docker compose ps
docker compose logs -f api
```

Compose démarre PostgreSQL, l'API sur http://localhost:8081 et l'application frontend sur http://localhost:8082. Les valeurs `.env` ne doivent pas être commitées.

---

## Kubernetes

Les manifestes disponibles dans `k8s/` déploient l'application, PostgreSQL et un service interne.

### Déploiement

```bash
kubectl create namespace smartcampus-dev --dry-run=client -o yaml | kubectl apply -f -
DB_PASSWORD='mot-de-passe-local' bash scripts/create-secret.sh
kubectl apply -n smartcampus-dev -f k8s/configmap.yaml
kubectl apply -n smartcampus-dev -f k8s/postgres.yaml
kubectl apply -n smartcampus-dev -f k8s/deployment.yaml
kubectl apply -n smartcampus-dev -f k8s/service.yaml
kubectl apply -n smartcampus-dev -f k8s/frontend.yaml
```

### Vérification

```bash
kubectl get pods -n smartcampus-dev
kubectl get services -n smartcampus-dev
kubectl rollout status deployment/smartcampus -n smartcampus-dev
kubectl rollout status deployment/smartcampus-frontend -n smartcampus-dev
```

Le script crée un Secret Kubernetes avec un mot de passe DB et un JWT partagé entre réplicas ; il complète les clés manquantes d'un Secret déjà présent sans afficher les valeurs.

Avant le déploiement, adaptez les valeurs suivantes :

- URL de base de données dans `k8s/configmap.yaml`
- image dans `k8s/deployment.yaml`
- nom d'hôte frontend et nombre de réplicas selon les besoins

Pour accéder au frontend dans Minikube : `minikube service smartcampus-frontend -n smartcampus-dev`.
---

## Tests

Lancer tous les tests Maven :

```bash
mvn test
```

Lancer uniquement la vérification frontend :

```bash
cd frontend
npm test
npm run lint
npm run build
```

---

## Variables de production

Avant une mise en production :

- remplacer toutes les valeurs de démonstration ;
- définir une clé `JWT_SECRET` longue et aléatoire ;
- définir `ADMIN_SECRET` ;
- définir un `JWT_SECRET` stable, partagé entre toutes les instances ;
- restreindre `FRONTEND_URL` aux domaines autorisés ;
- fournir les identifiants PostgreSQL via un gestionnaire de secrets ;
- activer HTTPS ;
- sauvegarder régulièrement le volume PostgreSQL ;
- vérifier les sondes de santé avant toute exposition publique.

---

## Équipe

Projet réalisé dans le cadre du module DevOps à l'École Nationale des Sciences Appliquées de Khouribga.

---

<div align="center">

**SmartCampus** — Réservation intelligente des infrastructures universitaires

</div>
