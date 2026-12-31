# obs-document-service

Java 25 / Spring Boot 4.0.11 / Spring Data JPA / PostgreSQL / Flyway. Сервіс генерує незмінні українські HTML-заяви на строковий кредит, кредитну лінію або овердрафт. Реєстрація й перевірка CMS-підпису делегуються наявному obs-esign-service через mTLS gRPC; локальної імітації підпису немає.

## Запуск і перевірки

Для запуску потрібен SunJSSE з `X25519MLKEM768` (перевірено на Temurin 25.0.5.1). [Спільна політика TLS 1.3](../obs-tls/README.md) забороняє класичний обмін ключами. Перед прямим викликом Maven виконайте `mvn -f ../obs-tls/pom.xml install`.

```sh
mvn verify
mvn spring-boot:run
```

Задайте env зі `.env.example` (експортувати самостійно); сервер використовує HTTPS. Flyway створює schema `documents`; Hibernate лише validate. Тести запускають реальні міграції/JPA на H2 PostgreSQL mode; та сама перевірка на окремій PostgreSQL test DB:

```sh
mvn verify -Dspring.datasource.url=jdbc:postgresql://localhost:5432/document_test -Dspring.datasource.username=document_test -Dspring.datasource.password=local-test-password
```

Esign у тестах замінений портом із контрольованими відповідями. Тести перевіряють immutable/idempotent generation, escaping, loan templates, tenant boundaries, envelope/content binding, rejection test evidence та TLS workload guard. Робоча криптографія залишається в Esign.

## Контракт

Усі маршрути під `/internal/v1/documents` вимагають реальний перевірений TLS peer certificate з одним URI SAN, який входить у `DOCUMENT_CALLERS`. Workload headers або Bearer без сертифіката не приймаються. Сервіс не публікується через public gateway; Loan перевіряє customer authorization і викликає ці endpoints.

| Метод і шлях | Контракт |
| --- | --- |
| POST `/` | GenerateDocument та Idempotency-Key; незмінний документ |
| GET `/{id}?clientId=...` | Metadata, tenant scope |
| GET `/{id}/content?clientId=...` | Точні UTF-8 HTML bytes, X-Content-Hash |
| POST `/{id}/signing-requests?clientId=...` | RegisterDocument в Esign; повертає signingHash/signingContentBase64 |
| POST `/{id}/signatures?clientId=...` | Corporate Bearer, Idempotency-Key, `{keyId,signatureBase64}`; AddSignature в Esign |
| GET `/{id}/evidence?clientId=...` | ReadAuthorization; state SIGNED тільки після перевірки всіх bindings |

GenerateDocument: `{clientId,applicationId,applicationRevision,loanType,templateCode,templateVersion,applicantUserId,data}`. Усі ID UUIDv7; templateVersion — integer. Data — sorted map рядків, обов'язкові productCode,productName,amount,currency,termMonths,annualInterestRate. Додаткові поля також екрануються і включаються в підписаний документ. paymentSchedule до 256 KiB, інші значення до 4096 символів, до 64 полів.

Registry version 1: TERM_LOAN → TERM_LOAN_APPLICATION, CREDIT_LINE → CREDIT_LINE_APPLICATION, OVERDRAFT → OVERDRAFT_APPLICATION. Невідповідність типу/code/version дає 422. Це шаблони заяви; вони не підміняють approved договір конкретного банку. Формат — HTML, не PDF.

Підписуються точні bytes `signingContentBase64`, повернені Esign: envelope містить hash та raw HTML payloadBase64. Raw HTML не є signing envelope. Evidence містить request/client/resource/revision/content/signing hashes, public certificate/CMS signatures та signedContentBase64. Documents перевіряє заявника, VERIFIED state, bytes, SHA-256, expiry, відсутність testSigning/test approvals; не створює власних криптографічних тверджень.

Idempotency-Key повторно повертає ті самі immutable bytes; зміна даних із тим самим ключем дає 409. Для однієї applicationRevision дозволений один документ. Signing window — 24 години від генерації. Після завершення строку потрібна нова заявка/редакція; UI не отримує новий signing request для старих підписаних умов. Remote calls виконуються поза JPA transaction; signing registration відновлюється стабільним ключем document UUID.

## Налаштування

`DOCUMENT_DB_URL/USERNAME/PASSWORD`, `DOCUMENT_HTTP_PORT` (8080), `DOCUMENT_TLS_CERTIFICATE/PRIVATE_KEY/CA`, `DOCUMENT_CALLERS` (comma-separated SPIFFE URI SANs).

`DOCUMENT_ESIGN_ADDRESS`, `DOCUMENT_ESIGN_TLS_CERTIFICATE/PRIVATE_KEY/CA`, `DOCUMENT_ESIGN_DEADLINE_MS` (3000). Неповна конфігурація відхиляється; без Esign signing operations повертають 503. Додайте document workload до Esign allowlists `ESIGN_DOCUMENT_OWNERS`, `ESIGN_DELEGATED_CALLERS` та `ESIGN_EVIDENCE_READERS`. Заявник повинен мати DOCUMENTS_CREATE/CREATE. Усі HTML значення екрануються, невідомий template не приймається, bearer/private key не зберігаються.
