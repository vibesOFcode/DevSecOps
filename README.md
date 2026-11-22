# Authentification et autorisation interservices

Projet Java/Spring Boot importable dans IntelliJ IDEA via le `pom.xml` à la racine.

## Choix de sécurité

La solution implémentée utilise OAuth 2.0 avec le flux **Client Credentials**, des jetons **JWT RSA-SHA256 signés** et une autorisation combinant **RBAC** (rôle `CLIENT` ou `SERVICE`) et **scopes** (`order.create`, `catalog.read`, `payment.create`). Le service d'authentification joue le rôle de serveur d'autorisation ; chaque service métier vérifie localement les jetons via la JWKS publiée par l'autorisation.

## Architecture

- `auth-service` : émission et publication des clés de vérification des jetons.
- `order-service` : point d'entrée de la démonstration ; coordonne catalogue et paiement.
- `catalog-service` : fournit les détails du produit de démonstration.
- `payment-service` : traite la demande de paiement de démonstration.

Le parcours métier attendu est : client → commandes → catalogue → paiement.

## Démarrer la base

Prérequis : JDK 21 et Maven 3.9+.

À la racine du projet :

```powershell
mvn test
```

Les services peuvent être lancés séparément avec `mvn spring-boot:run` depuis leur dossier.

| Service | Port | Endpoint de démonstration |
|---|---:|---|
| Authentification | 8081 | `POST /oauth2/token` |
| Catalogue | 8082 | `GET /api/catalog/products/demo` |
| Paiement | 8083 | `POST /api/payments` |
| Commandes | 8084 | `GET /api/orders/demo` |

## Obtenir un jeton et tester

```powershell
$body = 'grant_type=client_credentials'
$basic = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes('demo-client:demo-client-secret'))
$tokenResponse = Invoke-RestMethod -Method Post `
  -Uri 'http://localhost:8081/oauth2/token' `
  -Headers @{ Authorization = "Basic $basic" } `
  -ContentType 'application/x-www-form-urlencoded' `
  -Body $body

$headers = @{ Authorization = "Bearer $($tokenResponse.access_token)" }
Invoke-RestMethod -Uri 'http://localhost:8084/api/orders/demo' -Headers $headers
```

Sans jeton, les services métier répondent `401`. Avec un jeton ne contenant pas le scope ou le rôle requis, ils répondent `403`.

## Démonstration automatique

Après construction, lancer :

```powershell
mvn clean package -DskipTests
.\run-demo.ps1
```

Le script démarre les quatre applications, attend que le serveur d'autorisation soit prêt, obtient un JWT et exécute une commande complète.

## Livrables

- Rapport détaillé : [RAPPORT.md](C:/Users/AYA/Desktop/DevsecOPS_prj/RAPPORT.md)
- Archive Maven à importer dans IntelliJ : `pom.xml` à la racine.
- Tests unitaires : `auth-service/src/test`.
