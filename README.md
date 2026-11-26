# TA API Wrapper

Spring Boot wrapper for Transaction Analysts APIs with SHA-512 request signing, token support, TLS truststore configuration, and JSON request/response logging.

## Docker

1. Export credentials:

```bash
export TA_USER_ID='your-user-id'
export TA_SECRET_KEY='your-secret-key'
```

2. Build and start:

```bash
docker compose up --build -d
```

The API is available on `http://localhost:9081`.

### Endpoints

```bash
# Create token
curl -X POST http://localhost:9081/api/ta/token

# Call a TA endpoint; X-Token is supplied by the caller
curl -X POST http://localhost:9081/api/ta/call/Balance_Verification \
  -H 'X-Token: YOUR_TA_TOKEN' \
  -H 'Content-Type: application/json' \
  -d '{"MobileNumber":"9999999999"}'
```

## Local run

```bash
TA_USER_ID='your-user-id' TA_SECRET_KEY='your-secret-key' ./mvnw spring-boot:run
```

Tests:

```bash
./mvnw test
```
