# SmartCampus — synthèse de l'audit et des améliorations

## 1. Résumé du projet

SmartCampus est une application web de réservation et de gestion des espaces d'un campus. Elle permet aux étudiants et enseignants de rechercher des salles, de réserver des créneaux et de suivre leurs demandes. Les administrateurs gèrent les espaces, arbitrent les conflits, contrôlent les fermetures et consultent l'activité.

Le dépôt combine :

- un backend REST Java/Spring Boot 3.5, Java 21 et PostgreSQL;
- une interface React 18 construite avec Vite;
- des composants de déploiement Docker, Jenkins et Kubernetes;
- un petit service Python auxiliaire de vérification des identifiants, sans comptes codés en dur.

## 2. Fonctionnalités par profil

### Étudiant

- Créer un compte étudiant, se connecter et gérer sa session.
- Choisir sa filière et son groupe lors de l'inscription; le compte et ses réservations restent reliés à ce groupe.
- Parcourir les espaces et filtrer par nom, emplacement, capacité, équipement, date et disponibilité.
- Créer une réservation ponctuelle ou récurrente, consulter son historique, modifier ou annuler une demande.
- Rejoindre une liste d'attente après un conflit et confirmer une proposition de créneau.
- Recevoir des notifications dans l'application et exporter ses réservations au format ICS.

### Enseignant

- Utiliser les fonctions de réservation et de recherche disponibles aux étudiants.
- Bénéficier d'une priorité de réservation supérieure, calculée à partir de son rôle enregistré.
- Ne pas déplacer lui-même une réservation étudiante déjà confirmée; le cas relève de l'arbitrage administratif.

### Administrateur

- Gérer les salles, les comptes et les fermetures.
- Voir le planning global, filtrer les statistiques par période, salle et emplacement.
- Arbitrer les conflits en indiquant une justification; les personnes concernées sont notifiées.
- Exporter les données et rapports en CSV/PDF.

## 3. Règles métier actuellement appliquées

- Les rôles sont `STUDENT`, `TEACHER` et `ADMIN`; le rôle enseignant n'est pas proposé à l'inscription publique.
- La priorité vaut 2 pour un enseignant et 1 pour un étudiant. À priorité égale, l'ordre de création (FIFO) est conservé.
- Une demande enseignante peut supplanter une demande étudiante encore en attente. Une réservation étudiante confirmée nécessite une décision de l'administrateur, avec motif et notification.
- Une salle inactive, fermée ou trop petite est refusée indépendamment de la priorité.
- Les créneaux sont autorisés du lundi au samedi, de 08:00 à 20:00; une réservation dure de 30 minutes à 4 heures.
- Un étudiant peut avoir au plus trois réservations actives à venir.
- Les offres de la liste d'attente expirent après 30 minutes par défaut; l'enseignant est servi avant l'étudiant puis le FIFO départage les personnes du même rôle.
- Après trois échecs d'authentification, le compte est verrouillé pendant 15 minutes par défaut.
- Les groupes d'étudiants sont rattachés à une filière; les réservations peuvent référencer leur groupe et leur salle.

## 4. Écarts de départ et changements appliqués

| Domaine | État initial constaté | État après amélioration |
| --- | --- | --- |
| Réservation | Durée maximale de 8 h; plages de disponibilité pouvant aller jusqu'à 22 h; pas de quota étudiant de trois réservations | Durée de 30 min à 4 h, ouverture 08:00–20:00 du lundi au samedi, dimanche fermé, quota de trois réservations actives |
| Inscription | L'inscription publique permettait de choisir le rôle enseignant | L'inscription publique crée un étudiant; le rôle enseignant est attribué par l'administration |
| Connexion | Pas de verrouillage temporaire après des échecs répétés | Verrouillage après trois échecs, durée configurable |
| Recherche | Filtres d'espaces sans recherche combinée de créneau réel et de capacité | Recherche combinée par date, horaire, participants et filtres d'espace |
| Conflits | Pas de file d'attente dédiée après indisponibilité | File d'attente par créneau exact, priorité enseignante, FIFO, offre temporisée et notifications |
| Agenda | Pas d'export personnel iCalendar | Export ICS des réservations à venir |
| Pilotage | Statistiques et export CSV existants, sans rapport PDF ni planning global adapté | Planning administratif, occupation corrigée selon les horaires et fermetures, tendances et exports CSV/PDF filtrés |
| Environnement | Utilisateur non-root et contrôles opérationnels incomplets dans les manifests | Image backend non-root; ressources, probes et contexte de sécurité Kubernetes; tests frontend ajoutés au pipeline Jenkins |
| Identifiants de démonstration | Mots de passe codés en dur dans les comptes seedés | Un secret d'environnement distinct est requis pour chaque compte; aucun mot de passe par défaut |
| Données ENSA | Filières/classes campus absentes; espaces et activités de démonstration génériques | 4 filières, 15 salles de cours/groupes, LIPIM et LASTI transversaux, et exemples pour les autres types d'espaces |
| Service Python auxiliaire | Identifiants intégrés dans le code | Vérification du mot de passe déléguée à un vérificateur fourni par l'appelant |

Les fonctions qui existaient déjà — réservations récurrentes, fermetures, notifications, exports CSV, gestion administrative et arbitrage — ont été conservées et raccordées aux règles mises à jour.

## 5. Principaux parcours

1. **Réserver** : l'utilisateur cherche un créneau; le serveur revérifie les horaires, la capacité, les fermetures, le quota et les conflits avant de créer une réservation.
2. **Résoudre un conflit** : les demandes concurrentes sont comparées selon le rôle puis le FIFO; une réservation étudiante confirmée est protégée jusqu'à une décision administrative justifiée.
3. **Attendre un créneau** : lorsque le créneau exact se libère, l'offre est envoyée au meilleur candidat; le bénéficiaire doit la confirmer avant expiration et les règles sont revérifiées.
4. **Administrer** : l'administrateur gère les espaces et fermetures, arbitre les demandes et suit les réservations dans le calendrier et les rapports.

## 6. Vérifications exécutées

- Backend : `mvn clean test -q` sous JDK 21 — **65 tests réussis, 0 échec, 3 tests d'intégration PostgreSQL ignorés** faute de base de test configurée.
- Frontend : `npm test` — **1 test réussi**; `npm run lint` — réussi; `npm run build` — réussi.
- Python : `python -m unittest discover -s src -p "test_*.py" -v` — **3 tests réussis**.
- Docker Compose : configuration syntaxiquement valide avec des valeurs fictives temporaires pour les variables d'environnement requises.
- Kubernetes : les cinq manifests YAML ont été analysés sans erreur.
- Non vérifiés en exécution : construction/lancement d'image Docker (daemon Docker indisponible), application sur un cluster Kubernetes (aucun cluster joignable) et exécution du pipeline Jenkins (Jenkins/Groovy absent). Le YAML Kubernetes est validé syntaxiquement, pas contre le schéma d'un serveur Kubernetes.

## 7. Limites et points de vigilance

- Les tests PostgreSQL et les parcours REST ne sont pas exécutés sur une base réelle dans cet environnement; les tests unitaires ne remplacent pas une validation d'intégration.
- La liste d'attente regroupe uniquement les demandes du même créneau exact; les créneaux partiellement chevauchants constituent des files distinctes.
- Le déplacement d'une réservation confirmée par l'administration reste soumis aux règles de fermeture et à la disponibilité d'une salle alternative compatible.
- Le rôle est actuellement persisté avec un mapping ordinal historique. Une migration vers un stockage textuel ne doit pas être faite sans migration de données vérifiée.
- Les capacités et emplacements seedés sont provisoires et doivent être confirmés par l'administration. Le seeder conserve l'historique et désactive seulement les anciens laboratoires génériques qu'il reconnaît.
- Les comptes de démonstration restent destinés au développement. Le seeder est désactivé par défaut, exige des mots de passe fournis par l'environnement et est exclu du profil Spring `prod`.
- L'envoi d'e-mails dépend de la configuration SMTP et reste désactivé par défaut; les notifications in-app restent disponibles.

## 8. Suites recommandées

1. Exécuter les tests d'intégration avec PostgreSQL via `TEST_DATABASE_URL` et ajouter une validation HTTP de bout en bout.
2. Introduire, après vérification des données existantes, des migrations versionnées pour le schéma et les rôles.
3. Étudier l'unification des files d'attente pour les créneaux qui se chevauchent partiellement.
4. Valider l'image, les déploiements Kubernetes et la pipeline Jenkins dans leurs environnements réels.

Les modifications et cette synthèse sont laissées dans l'arbre de travail; aucun commit ni push n'a été effectué.
