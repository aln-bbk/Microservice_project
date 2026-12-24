# Kubernetes / Minikube deployment

This folder contains the Kubernetes deployment for the existing Docker Compose application.

## Architecture mapped from compose.yaml

Application workloads:
- api-gateway (8080)
- authentification-service / auth-service (8081)
- user-service (8080)
- order-service (8082)
- payment-service (8083)

Infrastructure:
- 3 separate PostgreSQL instances (user, auth, order)
- MongoDB for payment-service
- Redis for user-service
- single-node Kafka

All components are in namespace `microservices`. Only the API Gateway is exposed through Ingress. Other app and infrastructure Services are ClusterIP-only.

## Prerequisites

- Docker Desktop running
- Minikube cluster running with Docker driver
- kubectl installed
- Minikube Ingress addon

Run all commands below in PowerShell, from the project root (the directory containing `compose.yaml`).

## 1. Start Minikube and enable Ingress

```powershell
minikube start --driver=docker
minikube addons enable ingress
kubectl config use-context minikube
```

## 2. Create namespace and ConfigMap

```powershell
kubectl apply -f .\k8s\00-config.yaml
```

## 3. Create secrets locally

Create these three Kubernetes Secrets manually before applying the infrastructure and application manifests:

- `app-secrets`: `DB_PASSWORD`, `AUTH_DB_PASSWORD`, `ORDER_DB_PASSWORD`, `INTERNAL_API_KEY`, and `BOOTSTRAP_ADMIN_PASSWORD`.
- `auth-jwt-keys`: `private.pem` and `public.pem`.
- `jwt-public-key`: `public.pem`.

Use strong local development passwords. The example configuration enables the bootstrap administrator `admin` with user ID `900000000`; choose a strong local password for it. Do not commit real passwords or private keys to Git.

```powershell
kubectl create secret generic app-secrets -n microservices `
  --from-literal=DB_PASSWORD='CHANGE_ME_USER_DB_PASSWORD' `
  --from-literal=AUTH_DB_PASSWORD='CHANGE_ME_AUTH_DB_PASSWORD' `
  --from-literal=ORDER_DB_PASSWORD='CHANGE_ME_ORDER_DB_PASSWORD' `
  --from-literal=INTERNAL_API_KEY='CHANGE_ME_LONG_RANDOM_INTERNAL_KEY' `
  --from-literal=BOOTSTRAP_ADMIN_PASSWORD='CHANGE_ME_ADMIN_PASSWORD'
```

The application expects the JWT key pair used by the Authentication Service. This command uses the existing development keys under `authentification-service/src/main/resources/keys`. For a real deployment, replace these with a securely managed key pair; do not use development keys in production.

```powershell
kubectl create secret generic auth-jwt-keys -n microservices `
  --from-file=private.pem=.\authentification-service\src\main\resources\keys\private.pem `
  --from-file=public.pem=.\authentification-service\src\main\resources\keys\public.pem

kubectl create secret generic jwt-public-key -n microservices `
  --from-file=public.pem=.\authentification-service\src\main\resources\keys\public.pem
```

If you need to change a Secret after creating it, use delete plus recreate, or generate YAML with `kubectl create secret ... --dry-run=client -o yaml | kubectl apply -f -`.

## 4. Build the five application images inside Minikube's Docker daemon

This makes the images directly available to the Minikube node without pushing them to Docker Hub.

```powershell
minikube docker-env --shell powershell | Invoke-Expression

docker build -t auth-service:local .\authentification-service
docker build -t user-service:local .\user-service
docker build -t order-service:local .\order-service
docker build -t payment-service:local .\payment-service
docker build -t api-gateway:local .\api-gateway
```

The first build downloads Maven and Java base images and can take several minutes.

## 5. Deploy infrastructure, applications, and Ingress

```powershell
kubectl apply -f .\k8s\01-infrastructure.yaml
kubectl apply -f .\k8s\02-applications.yaml
kubectl apply -f .\k8s\03-ingress.yaml
```

Wait for the database, Redis, and Kafka pods to become ready. Application pods may restart while their dependencies are starting; inspect logs if they do not recover.

```powershell
kubectl get pods -n microservices -w
```

In another PowerShell window:

```powershell
kubectl get svc -n microservices
kubectl get ingress -n microservices
kubectl get pvc -n microservices
```

## 6. Access the API Gateway

Get the Minikube node IP:

```powershell
minikube ip
```

Edit `C:\Windows\System32\drivers\etc\hosts` as Administrator and map the Minikube IP:

```text
<MINIKUBE_IP> microservices.local
```

Then browse to:

```text
http://microservices.local
```

The gateway may return HTTP 401 at `/` because the application is secured; that can still confirm the route reaches the gateway. Test actual API routes with the authentication flow used by the project.

## 7. Useful diagnostics

```powershell
kubectl get pods -n microservices
kubectl describe pod -n microservices <POD_NAME>
kubectl logs -n microservices deployment/auth-service
kubectl logs -n microservices deployment/user-service
kubectl logs -n microservices deployment/order-service
kubectl logs -n microservices deployment/payment-service
kubectl logs -n microservices deployment/api-gateway
kubectl get events -n microservices --sort-by=.lastTimestamp
```

Check endpoint backing Pods:

```powershell
kubectl get endpoints -n microservices
```

To inspect probe results:

```powershell
kubectl describe pod -n microservices <POD_NAME>
```

## 8. Delete the deployment

Keep persistent data:

```powershell
kubectl delete -f .\k8s\03-ingress.yaml
kubectl delete -f .\k8s\02-applications.yaml
kubectl delete -f .\k8s\01-infrastructure.yaml
kubectl delete -f .\k8s\00-config.yaml
```

Delete persistent data as well:

```powershell
kubectl delete pvc --all -n microservices
kubectl delete namespace microservices
```

## Notes / items to validate

- The manifests enable Spring Boot Actuator liveness/readiness groups. The health endpoints are permitted by Spring Security for Kubernetes probes; business endpoints remain protected. Verify `/actuator/health/liveness` and `/actuator/health/readiness` after startup.
- PostgreSQL, MongoDB, Redis, and Kafka use PersistentVolumeClaims (PVCs), so their data survives Pod recreation in this Minikube cluster. Minikube's default StorageClass dynamically provisions local volumes.
- This is a local learning deployment, not a production-hardened setup. It uses single replicas, plaintext internal Kafka, local development JWT keys, and no TLS.
- The Compose configuration uses the existing key files under `secrets/`. The Kubernetes commands above use the key files under `authentification-service/src/main/resources/keys`; both locations exist in this project.
- The archive's Compose configuration contains no frontend container; API Gateway is the externally exposed entry point.
- Payment MongoDB is configured here to use the local MongoDB container, matching the Compose fallback (`mongodb://payment-mongodb:27017/payment_service`) rather than an Atlas URI from `.env`.