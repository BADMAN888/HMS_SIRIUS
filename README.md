# HMS Sirius

HMS Sirius — система керування готелем. Вона об’єднує бронювання, гостей і групи, тарифи, рахунки, нарахування та платежі, касові зміни, баланс-рахунки, документи й операції з номерним фондом.

## Архітектура

Застосунок побудований на Spring Boot 4.1, Java 25, PostgreSQL і Flyway. REST API організований за бізнес-областями.

| Пакет | Призначення |
| --- | --- |
| `config` | Конфігурація Spring, часовий пояс і створення початкового адміністратора |
| `controller` | HTTP REST endpoints і перевірка запитів |
| `dto` | Об’єкти запитів і відповідей API |
| `service` | Бізнес-логіка: автентифікація, бронювання, готелі, профілі та фінанси |
| `store.entity` | JPA-сутності та зв’язки з таблицями PostgreSQL |
| `store.repository` | Репозиторії й запити до бази даних |
| `store.enums` | Спільні статуси й типи предметної області |
| `security` | JWT, ролі, доступ до готелів і захисні фільтри |
| `mappers` | Перетворення між JPA-сутностями та DTO |
| `document` | Створення документів і надсилання листів |
| `validation` | Перевірки формату та бізнес-обмежень запитів |
| `exception` | Обробка помилок API |

SQL-міграції зберігаються в `src/main/resources/db/migration`. Flyway застосовує їх під час запуску, Hibernate перевіряє відповідність схеми через `ddl-auto=validate`.

## Вимоги

- JDK 25.
- Docker та Docker Compose для повного запуску і Testcontainers тестів.
- OpenSSL для генерації секрету JWT.

Переконайтеся, що `java -version` показує Java 25, а Docker працює.

## Налаштування середовища

Скопіюйте `.env.example` у `.env` і встановіть власні значення. Файл `.env` ігнорується Git.

Згенеруйте секрет JWT командою:

```sh
openssl rand -base64 32
```

Вставте результат у `JWT_SECRET_BASE64`. Не використовуйте приклад або секрет із тестів у робочому середовищі.

| Змінна | Призначення | Значення за замовчуванням / вимога |
| --- | --- | --- |
| `DB_NAME` | Назва бази PostgreSQL у Docker Compose | `sirius` |
| `DB_USERNAME` | Користувач PostgreSQL | `hms_sirius` у Compose; у `prod` обов’язковий |
| `DB_PASSWORD` | Пароль PostgreSQL | У Compose і `prod` обов’язковий |
| `SPRING_DATASOURCE_URL` | Повний JDBC URL, якщо треба перевизначити | `jdbc:postgresql://localhost:5432/sirius` |
| `SPRING_DATASOURCE_USERNAME` | Перевизначення імені користувача БД | Якщо відсутнє, використовується `DB_USERNAME` |
| `SPRING_DATASOURCE_PASSWORD` | Перевизначення пароля БД | Якщо відсутнє, використовується `DB_PASSWORD` |
| `JWT_SECRET_BASE64` | Base64-секрет для підпису JWT, мінімум 32 байти після декодування | Обов’язковий у `prod` і Compose |
| `APP_DATA_ENCRYPTION_KEY_BASE64` | AES-256 ключ для шифрування номерів документів гостей | Обов’язковий у `prod`; згенеруйте через `openssl rand -base64 32` |
| `APP_DATA_ENCRYPTION_KEY_ID` | Ідентифікатор активного ключа, який префіксується до шифротексту | `v1`; змінюйте під час ротації ключа |
| `APP_DATA_ENCRYPTION_PREVIOUS_KEYS` | Старі ключі для читання раніше зашифрованих значень, формат `keyId=base64,keyId2=base64` | Порожній; зберігайте тут старі ключі під час ротації |
| `APP_DATA_ENCRYPTION_HASH_KEY_BASE64` | Окремий секрет HMAC-SHA256 для пошуку та унікальності номерів документів | Обов’язковий у `prod`; згенеруйте окремо через `openssl rand -base64 32` |
| `JWT_ACCESS_TOKEN_TTL` | Тривалість access token | `15m` |
| `APP_BOOTSTRAP_ADMIN_EMAIL` | Email початкового адміністратора | Не заданий за замовчуванням |
| `APP_BOOTSTRAP_ADMIN_PASSWORD` | Пароль початкового адміністратора | Не заданий; мінімум 12 символів |
| `APP_CORS_ALLOWED_ORIGINS` | Дозволені браузерні origins через кому | `http://localhost:4200,http://127.0.0.1:4200` |
| `SMTP_HOST` | SMTP-сервер | `localhost` |
| `SMTP_PORT` | SMTP-порт | `25` |
| `SMTP_USERNAME` | Ім’я користувача SMTP | Порожнє |
| `SMTP_PASSWORD` | Пароль SMTP | Порожній |
| `APP_MAIL_FROM` | Адреса відправника листів | Порожня; потрібна для надсилання документів email’ом |
| `APP_TIME_ZONE` | Часовий пояс сервісу | `Europe/Kyiv` |
| `APP_SELF_REGISTRATION_ENABLED` | Публічна реєстрація користувачів | `false` |
| `APP_SWAGGER_ENABLED` | Увімкнути Swagger UI та OpenAPI | `false`; профіль `local` вмикає за замовчуванням |
| `SPRING_PROFILES_ACTIVE` | Активний профіль Spring | Compose використовує `prod`; локально вкажіть `local` |

Додаткові параметри захисту автентифікації: `APP_AUTH_MAX_FAILED_ATTEMPTS` (5), `APP_AUTH_LOCKOUT_DURATION` (`15m`), `APP_AUTH_RATE_LIMIT_MAX_REQUESTS` (10), `APP_AUTH_RATE_LIMIT_WINDOW` (`1m`) і `APP_AUTH_REFRESH_TOKEN_CLEANUP_INTERVAL` (`1h`). Для керування касами доступний `APP_CASH_AUTO_OPEN_SHIFT` (`true`).

## Профілі Spring

| Профіль | Поведінка |
| --- | --- |
| `local` | Локальна розробка; Swagger увімкнений за замовчуванням, якщо `APP_SWAGGER_ENABLED` не перевизначений |
| `prod` | Production-конфігурація; запуск без `JWT_SECRET_BASE64` або облікових даних БД заборонений; Compose активує цей профіль за замовчуванням |
| `sqltrace` | Додаткове SQL та bind-parameter логування для діагностики; може записувати персональні дані у логи |

Профіль `sqltrace` можна поєднати з іншим: `SPRING_PROFILES_ACTIVE=local,sqltrace`. Використовуйте його лише для діагностики.

## Перший запуск локально

1. Заповніть `.env`, зокрема пароль БД і JWT-секрет. Для першого запуску заповніть також `APP_BOOTSTRAP_ADMIN_EMAIL` та `APP_BOOTSTRAP_ADMIN_PASSWORD`.
2. Запустіть PostgreSQL із Compose:

   ```sh
   docker compose up -d postgres
   ```

3. Завантажте значення `.env` у середовище поточного термінала і запустіть застосунок локально з профілем `local`:

   ```sh
   # Linux/macOS
   set -a
   . ./.env
   set +a
   export SPRING_PROFILES_ACTIVE=local
   ./gradlew bootRun
   ```

   У PowerShell:

   ```powershell
   Get-Content .env | ForEach-Object {
       if ($_ -match '^([^#=]+)=(.*)$') {
           [Environment]::SetEnvironmentVariable($matches[1], $matches[2], 'Process')
       }
   }
   $env:SPRING_PROFILES_ACTIVE = 'local'
   .\gradlew.bat bootRun
   ```

   API буде доступне на `http://localhost:8080`. Коли Swagger увімкнений, UI доступний за адресою `http://localhost:8080/swagger-ui/index.html`, OpenAPI — `http://localhost:8080/v3/api-docs`.

## Запуск через Docker Compose

Після налаштування `.env` запустіть базу даних і застосунок:

```sh
docker compose up --build -d
```

Compose чекає, поки PostgreSQL стане healthy, а застосунок має власний healthcheck на `/actuator/health`. Перевірити стан можна командою `docker compose ps`. Compose запускає профіль `prod`, тому Swagger вимкнений за замовчуванням.

## Початковий адміністратор

Щоб автоматично створити першого адміністратора, задайте `APP_BOOTSTRAP_ADMIN_EMAIL` і `APP_BOOTSTRAP_ADMIN_PASSWORD` до першого запуску. Пароль має містити щонайменше 12 символів. Ініціалізатор створює адміністратора лише якщо користувача з таким email ще немає. Якщо ці змінні порожні, автоматичний адміністратор не створюється; застосунок повідомить про його відсутність у логах. Збережіть облікові дані в менеджері секретів і не додавайте їх до Git.

## Тести

Запустіть повний набір модульних та інтеграційних тестів:

```sh
./gradlew test
```

Або зберіть застосунок і виконайте всі перевірки:

```sh
./gradlew build
```

Інтеграційні тести мають тег `integration` і запускають PostgreSQL 16 через Testcontainers. Для них потрібен запущений Docker daemon. CI запускає `./gradlew build` на GitHub Actions із JDK 25.
