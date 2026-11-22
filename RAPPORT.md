# Rapport de projet

# Authentification et autorisation interservices

## 1. Objet

Ce projet met en oeuvre une application Java de démonstration composée de quatre applications Spring Boot :

1. `auth-service` : serveur d'autorisation.
2. `order-service` : point d'entrée orchestration des commandes.
3. `catalog-service` : consultation des produits.
4. `payment-service` : création des paiements.

Le parcours démontré est :

`client -> order-service -> catalog-service -> payment-service`

## 2. Mécanisme retenu

La solution combine trois mécanismes cohérents :

- OAuth 2.0 avec le flux `Client Credentials`.
- JWT RSA-SHA256 pour représenter la délégation technique entre services.
- RBAC combiné à des scopes OAuth pour appliquer des permissions fines.

Le flux `Client Credentials` est adapté aux communications machine-à-machine : aucun utilisateur ni mot de passe utilisateur n'est nécessaire. Le JWT est court, signé et vérifiable localement par les services ressources.

## 3. Architecture

```text
+----------+     JWT client       +---------------+
| Client   | ------------------> | order-service |
+----------+                      +-------+-------+
                                          |
                           service token  |  service token
                                          v
+---------------+  Bearer + scope  +------------------+
| auth-service  | ---------------->| catalog-service  |
| /oauth2/token |                  | /api/catalog/... |
| /.well-known  |                  +------------------+
+-------+-------+                           |
        |                                   | Bearer
        | JWKS                              v
        |                          +------------------+
+-------+--------------------------| payment-service  |
| Services ressources valident JWT | /api/payments    |
+---------------------------------+------------------+
```

Chaque service ressource vérifie :

- la signature RSA avec la clé publique JWKS ;
- l'émetteur (`iss`) ;
- la durée de validité (`exp`) ;
- le rôle attendu ;
- le scope attendu.

## 4. Matrice d'autorisation

| Client | Rôle | Scopes | Autorisations |
|---|---|---|---|
| `demo-client` | `CLIENT` | `order.create` | Appeler `order-service` |
| `order-service` | `SERVICE` | `catalog.read` | Lire le catalogue |
| `order-service` | `SERVICE` | `payment.create` | Créer un paiement |

Les endpoints sont donc protégés de manière différenciée :

- `GET /api/catalog/products/{id}` exige `ROLE_SERVICE` et `SCOPE_catalog.read`.
- `POST /api/payments` exige `ROLE_SERVICE` et `SCOPE_payment.create`.
- `GET /api/orders/demo` exige `ROLE_CLIENT` et `SCOPE_order.create`.

## 5. JWT

Exemple des claims essentiels :

```json
{
  "iss": "http://localhost:8081",
  "sub": "order-service",
  "aud": "interservices-api",
  "scope": "catalog.read payment.create",
  "roles": ["SERVICE"],
  "exp": 600
}
```

Les jetons sont signés en RSA-SHA256 et expirent après dix minutes. La clé publique est publiée à `/.well-known/jwks.json`.
La validation des ressources vérifie également l’audience `interservices-api`, les dates d’émission et d’expiration, ainsi que l’émetteur configuré.

## 6. Comparaison avec les solutions existantes

### OAuth 2.0 / JWT

Avantages :

- standard largement supporté ;
- absence d'échange de mots de passe utilisateur entre microservices ;
- jetons courts à forte valeur d'identité ;
- validation locale et faible dépendance réseau ;
- scopes compatibles avec une politique de moindre privilège ;
- interopérabilité avec les API gateways et les registres d'identité.

Inconvénients :

- révocation différée jusqu'à expiration ;
- taille supérieure à une simple session opaque ;
- gestion des clés, rotation et redémarrages à sécuriser ;
- risque accru si un secret ou une clé privée est divulgué ;
- JWT mal validé peut devenir une vulnérabilité.

### RBAC

Avantages :

- simple à comprendre et à appliquer ;
- nombre limité de rôles dans cette démonstration ;
- séparation claire des identités humaines et des identités techniques.

Inconvénients :

- explosion du nombre de rôles dans des organisations complexes ;
- peu adapté aux règles dépendantes du contexte ;
- nécessite RBAC + scopes ou règles ABAC pour gérer finement certains cas.

### Comparaison mTLS

Le mTLS authentifie fortement la connexion à partir de certificats X.509 et peut fournir une bonne identité réseau. Toutefois, il ne porte pas automatiquement les scopes métier ni la délégation utilisateur. Il peut compléter OAuth/JWT pour une défense Zero Trust en profondeur.

### Comparaison ABAC, PBAC et ReBAC

- ABAC offre des décisions fondées sur les attributs, mais augmente la complexité des politiques.
- PBAC centralise des politiques vers des moteurs comme OPA, au prix d'une infrastructure supplémentaire.
- ReBAC modélise les relations entre entités et convient aux documents/ressources partagés, mais est disproportionné pour cette application didactique.

## 7. Installation

Prérequis :

- JDK 21 ;
- Maven 3.9 ou supérieur ;
- IntelliJ IDEA.

Import dans IntelliJ :

1. `File > Open`.
2. Sélectionner le fichier `pom.xml` à la racine.
3. Choisir `Open as Project`.
4. Maven rechargera automatiquement les quatre modules.

Compilation :

```powershell
mvn clean test
mvn clean package
```

## 8. Exécution

Le script fourni compile s'il a été exécuté après une modification :

```powershell
mvn clean package -DskipTests
.\run-demo.ps1
```

Alternativement, lancer les JAR dans quatre terminaux :

```powershell
java -jar auth-service\target\auth-service-1.0.0-SNAPSHOT.jar
java -jar catalog-service\target\catalog-service-1.0.0-SNAPSHOT.jar
java -jar payment-service\target\payment-service-1.0.0-SNAPSHOT.jar
java -jar order-service\target\order-service-1.0.0-SNAPSHOT.jar
```

L'ordre de lancement peut être quelconque sauf que les requêtes nécessitent tous les services actifs.

## 9. Tests

### Émission d'un jeton

```powershell
$basic = [Convert]::ToBase64String(
  [Text.Encoding]::UTF8.GetBytes("demo-client:demo-client-secret"))
Invoke-RestMethod -Method Post `
  -Uri "http://localhost:8081/oauth2/token" `
  -Headers @{ Authorization = "Basic $basic" } `
  -ContentType "application/x-www-form-urlencoded" `
  -Body "grant_type=client_credentials"
```

### Accès autorisé

```powershell
$response = Invoke-RestMethod `
  -Uri "http://localhost:8084/api/orders/demo" `
  -Headers @{ Authorization = "Bearer $token" }
```

### Accès refusé sans jeton

```powershell
Invoke-RestMethod -Uri "http://localhost:8082/api/catalog/products/demo"
```

Résultat attendu : HTTP `401`.

### Mauvais scope

Un jeton `demo-client` sur le catalogue ne contient pas `catalog.read`. Résultat attendu : HTTP `403`.

### Appels interservices autorisés

Avec le client `order-service` :

- scope `catalog.read` sur le catalogue : HTTP `200` ;
- scope `payment.create` sur le paiement : HTTP `200`.

## 10. Résultats attendus

Le test complet doit retourner :

- une référence de commande ;
- les détails du produit ;
- un identifiant de paiement ;
- le statut `ACCEPTED`.

Les tests automatisés dans `auth-service/src/test` vérifient l'émission des deux types de jetons, leurs claims, les credentials invalides, le grant non supporté et la non-publication de la clé privée.

## 11. Sécurité et limites

La démonstration protège les endpoints mais conserve des credentials locales dans les classes. Pour un environnement réel :

- utiliser un coffre-fort de secrets ;
- déployer une base de clients OAuth ou Keycloak ;
- persister la clé de signature et mettre en place sa rotation ;
- activer HTTPS/TLS ;
- ajouter mTLS pour renforcer l'authentification réseau ;
- limiter les originaux CORS ;
- centraliser les logs d'audit ;
- ajouter une stratégie de révocation/réémission ;
- réduire encore les durées de vie des jetons ;
- ne pas placer le secret dans le code source ni les artefacts.

## 12. Conclusion

OAuth 2.0 avec Client Credentials, JWT et RBAC/scopes fournit un mécanisme standard, explicitement vérifiable et adapté aux trois communications interservices. La solution est suffisamment simple pour une démonstration pédagogique tout en restant compatible avec une évolution vers un fournisseur d'identité externe, une passerelle API ou un contrôle ABAC/PBAC complémentaire.
