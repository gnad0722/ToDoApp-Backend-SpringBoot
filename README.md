# ToDo Management Application — Backend

A backend for personal and shared to-do lists, tasks, notes and projects, built with **Spring Boot 4** and **Spring Modulith**. Besides planning your own work, users can add friends, **chat in real time**, **work on to-do lists and projects together**, and **share a read-only view of their day** with friends and family.

It provides JWT authentication with refresh tokens, password reset via email OTP, Redis caching, dynamic filtering with pagination, in-app and push notifications (Firebase Cloud Messaging), STOMP over WebSocket for live updates, and daily email reminders.

**Live API:** <https://gnad-todo.duckdns.org> · Swagger UI: <https://gnad-todo.duckdns.org/swagger-ui.html>. It runs on AWS EC2 with Docker Compose behind Nginx and HTTPS. See [Deployment](#deployment-aws-ec2).

**Frontend:** [ToDoApplication](https://github.com/gnad0722/ToDoApplication) (React + Vite).

## Features

- **Authentication & account**
  - Register (username, email, password, birthday) and log in with email + password.
  - Short-lived JWT access token plus a refresh token; refresh and logout endpoints.
  - Forgot password flow: OTP sent by email → verify OTP → reset password with a one-time reset token.
  - View and update the current user's profile (username, birthday).
- **To-do lists** — CRUD, the current user's lists with filtering and pagination, and an optional `isPrivate` flag that hides a list from people you share your schedule with.
- **Tasks** — CRUD inside a to-do list, expected start/end times, mark as done, filtering and pagination.
- **Notes** — one private note per task, visible only to the list owner.
- **Projects** — CRUD and the current user's projects with filtering and pagination.
- **Friends** — send, accept, decline or cancel friend requests by email; friend list with online status; unfriend; block and unblock.
- **Real-time chat** — 1-to-1 messages between friends over WebSocket (STOMP): live delivery, typing indicator, read receipts, unread counts, message history, editing (within 15 minutes) and deleting. Friends who are offline get a push notification.
- **Shared to-do lists and projects** — invite friends as **Editor** or **Viewer**; members create and complete tasks, claim or assign tasks, comment on tasks, and follow progress per member and an activity feed. Open screens update live.
- **Schedule sharing** — let a friend or family member see your day (read-only): all lists or selected ones, with full detail or only "Busy" time blocks. Day and week views.
- **Notifications** — every notification is stored (read / unread, recent list) and pushed to the user's devices through FCM, with the screen and ids the app should open.
- **Daily reminders** — a scheduled job runs every day at 00:00 (Asia/Bangkok) and emails each owner, and each member of a shared list, the to-do lists starting that day.
- **Business rules** — due dates cannot be in the past, end time must be after start time, birthday cannot be in the future.
- **Access control** — every list, task and note operation checks whether the caller is the owner or an active member. Lists you cannot access return `404`, so their ids are not revealed.
- **Caching** — users, tokens and other reference data are cached in Redis with configurable TTLs. Reads that need an access check (lists, projects, tasks, notes) are not cached.
- **Rate limits** — 30 chat messages per 10 seconds and 20 friend requests per hour per user (Redis counters).
- **Consistent responses** — every response (including errors and security errors) uses the same `success` / `data` / `message` envelope.

## Tech Stack

| Area | Technology |
|---|---|
| Language | Java 25 (Kotlin plugin configured with Lombok support) |
| Framework | Spring Boot 4.1, Spring Modulith 2.1 |
| Web | Spring Web MVC, Jakarta Bean Validation |
| Real time | Spring WebSocket with STOMP (in-memory broker) |
| Security | Spring Security, OAuth2 Resource Server (JWT), BCrypt |
| Persistence | Spring Data JPA / Hibernate, PostgreSQL 17 |
| Cache / rate limits | Redis (Spring Data Redis) |
| Push notifications | Firebase Admin SDK (Cloud Messaging) |
| Email | Spring Boot Mail (SMTP) |
| API docs | springdoc-openapi (Swagger UI) |
| Build / infra | Maven (wrapper included), Docker (multi-stage build), Docker Compose |
| Hosting | AWS EC2 (Ubuntu 24.04, Singapore), Elastic IP, Nginx reverse proxy, Let's Encrypt (Certbot), DuckDNS, GitHub Container Registry |

## Project Structure

The application is a modular monolith. Business features live in `module/`, shared infrastructure in `common/`.

```text
src/main/java/dev/gnad/SpringModulith/
├── common/
│   ├── api/          # ApiResponse, PageResponse, exceptions, global exception handler
│   ├── cache/        # Redis cache configuration & serialization strategies per cache
│   ├── config/       # Security, JWT, OpenAPI, scheduling configuration
│   ├── email/        # Email sender and email templates
│   ├── fcm/          # Firebase setup, device tokens, push delivery
│   ├── notification/ # Stored notifications, message types and texts
│   ├── otp/          # OTP generation and verification
│   ├── policy/       # Shared validation rules (time range, due date, birthday)
│   ├── ratelimit/    # Redis-backed rate limiter
│   ├── schedule/     # Reminder schedules and the daily cron job
│   ├── security/     # Token services, 401/403 handlers
│   ├── token/        # Refresh token & reset-password token (factory + strategy)
│   ├── transaction/  # Run an action after the database commit
│   ├── utility/filter/  # Dynamic filter parsing -> JPA Specifications
│   └── websocket/    # STOMP endpoint, socket JWT check, topic access, presence
└── module/
    ├── Auth/             # Register, login, tokens, password reset, profile
    ├── ToDoList/
    ├── Task/
    ├── Note/
    ├── Project/
    ├── Friendship/       # Friend requests, friend list, blocking
    ├── Chat/             # Conversations, messages, read state
    ├── Collaboration/    # Members, roles, access checks, comments, activity feed
    └── ScheduleSharing/  # Schedule shares, day and week views
```

Each module follows the same layout: `controller/`, `domain/` (entities, DTOs), `internal/repository/`, and `service/`.

More detail:

- [docs/social-features.md](docs/social-features.md) — friends, chat, collaboration and schedule sharing: rules, WebSocket destinations, request bodies.
- [docs/notification-module.md](docs/notification-module.md) — stored notifications and FCM push.

## Getting Started

### Prerequisites

- JDK 25
- Docker and Docker Compose (for PostgreSQL and Redis)
- An SMTP account for sending emails (e.g. a Gmail app password)
- A Firebase project service account for push notifications

### 1. Start PostgreSQL and Redis

```bash
docker compose up -d
```

This starts:

- PostgreSQL 17 on `localhost:5433` (database `ToDo`)
- Redis on `localhost:6379`

The `spring-boot-docker-compose` dependency can also start these containers automatically when the application runs.

### 2. Configure secrets

Secrets are read from environment variables, or from a `.env` file in the project root (git-ignored). Copy the template and fill it in:

```bash
cp .env.example .env
```

| Variable | Description |
|---|---|
| `DB_USERNAME` / `DB_PASSWORD` | PostgreSQL connection |
| `MAIL_USERNAME` / `MAIL_PASSWORD` | SMTP account used to send OTP and reminder emails |
| `JWT_SECRET` | Base64 key for signing access tokens (`openssl rand -base64 32`) |
| `WS_ALLOWED_ORIGINS` | Origins allowed to open the WebSocket, e.g. `https://app.example.com` (default `*`) |

Place the Firebase service account file at `src/main/resources/firebase/service-account.json` (git-ignored).

Other settings stay in `src/main/resources/application.yml`:

| Property | Description |
|---|---|
| `spring.datasource.url` | PostgreSQL URL |
| `spring.redis.host` / `port` | Redis connection |
| `spring.cache.ttl-user-data` | TTL in minutes for user-related caches |
| `spring.cache.ttl-reference-data` | TTL in minutes for other reference caches |
| `security.jwt.issuer` | JWT issuer |
| `security.jwt.access-token-minutes` | Access token lifetime (minutes) |
| `security.jwt.refresh-token-expiration` | Refresh token lifetime (milliseconds) |
| `security.jwt.reset-password-token-expiration` | Reset-password token lifetime (milliseconds) |
| `firebase.config.path` | Firebase service account path on the classpath |

Hibernate runs with `ddl-auto: update`, so tables and new columns are created automatically on startup.

### 3. Run the application

```bash
./mvnw spring-boot:run        # Linux / macOS
mvnw.cmd spring-boot:run      # Windows
```

The server starts on `http://localhost:8080`, and the WebSocket endpoint on `ws://localhost:8080/ws`.

### Run tests

```bash
./mvnw test
```

## API Documentation

Swagger UI and the OpenAPI spec:

| | Production | Local |
|---|---|---|
| Swagger UI | <https://gnad-todo.duckdns.org/swagger-ui.html> | `http://localhost:8080/swagger-ui.html` |
| OpenAPI JSON | <https://gnad-todo.duckdns.org/v3/api-docs> | `http://localhost:8080/v3/api-docs` |

Click **Authorize** and paste an access token to call protected endpoints. WebSocket destinations are not in Swagger; see [Real-time connection](#real-time-connection-websocket--stomp) below.

## Authentication

All endpoints require a bearer token except register, login, refresh, forgot-password, verify-otp, reset-password, the Swagger/OpenAPI paths, and the WebSocket handshake (the socket sends its token on the STOMP `CONNECT` frame instead).

```http
Authorization: Bearer <access_token>
```

### Register — `POST /api/auth/register`

```json
{
  "username": "demo_user",
  "email": "demo@example.com",
  "password": "ChangeMe123",
  "birthday": "2000-01-01T00:00:00"
}
```

Username ≥ 4 characters, password 6–72 characters, valid email, birthday required and not in the future.

### Login — `POST /api/auth/login`

```json
{ "email": "demo@example.com", "password": "ChangeMe123" }
```

Returns `accessToken`, `refreshToken`, and `tokenType`.

### Refresh / Logout — `POST /api/auth/refresh`, `POST /api/auth/logout`

```json
{ "rawToken": "<refresh_token>" }
```

Refresh returns a new token pair; logout revokes the refresh token.

### Forgot password

1. `POST /api/auth/forgot-password` with `{ "email": "demo@example.com" }` — sends an OTP to the email.
2. `POST /api/auth/verify-otp` with `{ "email": "demo@example.com", "otp": "123456" }` — returns a reset-password `token`.
3. `POST /api/auth/reset-password` with:

```json
{ "newPassword": "NewPass123", "resetPasswordToken": "<token>" }
```

## API Endpoints

### Auth — `/api/auth`

| Method | Endpoint | Auth | Description |
|---|---|---|---|
| `POST` | `/api/auth/register` | — | Register a user |
| `POST` | `/api/auth/login` | — | Log in, get access + refresh tokens |
| `POST` | `/api/auth/refresh` | — | Exchange a refresh token for new tokens |
| `POST` | `/api/auth/logout` | ✔ | Revoke a refresh token |
| `POST` | `/api/auth/forgot-password` | — | Send an OTP to the user's email |
| `POST` | `/api/auth/verify-otp` | — | Verify OTP, get a reset-password token |
| `POST` | `/api/auth/reset-password` | — | Set a new password |
| `GET` | `/api/auth/me` | ✔ | Get the current user's profile |
| `PATCH` | `/api/auth/update-profile` | ✔ | Update username and/or birthday |

### To-do lists — `/api/todo`

| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/api/todo/` | Create a to-do list (also creates its reminder schedule) |
| `GET` | `/api/todo/{id}` | Get a to-do list by ID (owner or member) |
| `PATCH` | `/api/todo/{id}` | Update a to-do list (owner) |
| `DELETE` | `/api/todo/{id}` | Delete a to-do list (owner) |
| `GET` | `/api/todo/me` | Current user's lists (filter + pagination) |
| `GET` | `/api/todo/user/{id}` | Lists of a user by ID; only allowed for your own ID |

```json
{ "topic": "Prepare for backend interview", "startTime": "2026-12-01T09:00:00", "isPrivate": false }
```

`topic` ≥ 10 characters, `startTime` required, `isPrivate` optional. Responses include `ownerId` and `isPrivate`.

### Tasks — `/api/task`

| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/api/task` | Create a task in a to-do list (owner or editor) |
| `GET` | `/api/task/{id}` | Get a task by ID |
| `PATCH` | `/api/task/{id}` | Update a task (owner or editor) |
| `DELETE` | `/api/task/{id}` | Delete a task (owner, or the editor who created it) |
| `PATCH` | `/api/task/done/{id}` | Mark a task as completed (owner or editor) |
| `GET` | `/api/task/todo/{id}` | Tasks of a to-do list (filter + pagination) |
| `POST` | `/api/task/{id}/claim` | Assign an unassigned task to yourself |
| `PUT` | `/api/task/{id}/assignee` | Assign `{ "userId": 7 }` or unassign `{ "userId": null }` |
| `GET` | `/api/task/assigned-to-me` | Tasks assigned to you across all lists |

```json
{
  "name": "Review Spring Security",
  "description": "Review JWT authentication and authorization",
  "toDoListId": 1,
  "expectStart": "2026-12-01T09:00:00",
  "expectEnd": "2026-12-01T10:30:00"
}
```

`name` ≥ 5 characters, `description` and `toDoListId` required, `expectEnd` must be after `expectStart`. Responses include `assigneeId`, `createdById`, `completedById` and `completedAt`.

### Notes — `/api/note`

A note is the list owner's private note on a task; members of a shared list use comments instead.

| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/api/note/` | Create a note for a task |
| `GET` | `/api/note/{taskId}` | Get the note of a task |
| `PUT` | `/api/note/{taskId}` | Update the note of a task |
| `DELETE` | `/api/note/{taskId}` | Delete the note of a task |

```json
{ "description": "Check the acceptance criteria before submitting.", "taskId": 1 }
```

`description` ≥ 10 characters, `taskId` required.

### Projects — `/api/project`

| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/api/project/` | Create a project |
| `GET` | `/api/project/{id}` | Get a project by ID (owner or member) |
| `PATCH` | `/api/project/{id}` | Update a project (owner) |
| `DELETE` | `/api/project/{id}` | Delete a project (owner) |
| `GET` | `/api/project/me` | Current user's projects (filter + pagination) |

```json
{
  "topic": "Backend Learning Plan",
  "description": "Organize backend development learning goals and milestones.",
  "startTime": "2026-12-01T09:00:00",
  "expectEnd": "2027-01-01T18:00:00"
}
```

`topic` ≥ 5 characters, `description` ≥ 20 characters. A project is also a to-do list, so its ID works with the task and collaboration endpoints.

### Friends — `/api/friends`

| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/api/friends/requests` | Send a friend request `{ "email": "friend@example.com" }` |
| `GET` | `/api/friends/requests?direction=incoming` | Pending requests (`incoming` or `outgoing`) |
| `POST` | `/api/friends/requests/{id}/accept` | Accept a request |
| `DELETE` | `/api/friends/requests/{id}` | Decline (receiver) or cancel (sender) |
| `GET` | `/api/friends` | Friend list with online status (pagination) |
| `DELETE` | `/api/friends/{friendId}` | Unfriend |
| `GET` | `/api/friends/blocked` | Users you blocked |
| `POST` | `/api/friends/{userId}/block` | Block a user |
| `DELETE` | `/api/friends/{userId}/block` | Unblock a user |

Unfriending revokes schedule shares between the two users. Blocking also removes both from each other's shared lists and stops chat.

### Chat — `/api/chat`

Messages are normally sent over the WebSocket; these endpoints cover history and a fallback for sending.

| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/api/chat/conversations` | Conversations with last message, unread count and online status |
| `GET` | `/api/chat/conversations/with/{friendId}` | Open (or create) the conversation with a friend |
| `GET` | `/api/chat/conversations/{id}/messages?before={messageId}&size=30` | History, newest first |
| `POST` | `/api/chat/conversations/{id}/read` | Mark as read `{ "upToMessageId": 120 }` (optional body) |
| `GET` | `/api/chat/unread-count` | Total unread messages |
| `POST` | `/api/chat/messages` | Send a message without the socket |
| `PATCH` | `/api/chat/messages/{id}` | Edit your message (within 15 minutes) |
| `DELETE` | `/api/chat/messages/{id}` | Delete your message |

```json
{ "toUserId": 7, "content": "Are we still going on Saturday?", "clientMessageId": "6f1c0e2a-1b7d-4f39-9a51-3c2d8e0b9f44" }
```

Friends only, at most 2,000 characters. Send a new UUID as `clientMessageId`; a retried message with the same ID is stored once.

### Shared lists — `/api/lists`

Works for to-do lists and projects (use the project ID as `listId`).

| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/api/lists/{listId}/members` | Invite friends `{ "userIds": [7, 9], "role": "EDITOR" }` (owner) |
| `GET` | `/api/lists/{listId}/members` | Owner and members, with assigned and completed task counts |
| `PATCH` | `/api/lists/{listId}/members/{userId}` | Change role `{ "role": "VIEWER" }` (owner) |
| `DELETE` | `/api/lists/{listId}/members/{userId}` | Remove a member (owner) |
| `DELETE` | `/api/lists/{listId}/members/me` | Leave a list |
| `GET` | `/api/lists/invitations` | Your pending invitations |
| `POST` | `/api/lists/invitations/{id}/accept` | Accept an invitation |
| `POST` | `/api/lists/invitations/{id}/decline` | Decline an invitation |
| `GET` | `/api/lists/shared-with-me` | Lists and projects you are a member of (pagination) |
| `GET` | `/api/lists/{listId}/activity?before={id}&size=30` | Activity feed, newest first |
| `GET` | `/api/task/{taskId}/comments` | Comments on a task (pagination) |
| `POST` | `/api/task/{taskId}/comments` | Add a comment `{ "content": "..." }` |
| `PATCH` | `/api/comments/{id}` | Edit your comment |
| `DELETE` | `/api/comments/{id}` | Delete your comment (the owner can delete any) |

**Roles**

| Action | Owner | Editor | Viewer |
|---|---|---|---|
| See the list, tasks, comments, members, progress, activity | ✔ | ✔ | ✔ |
| Comment on tasks | ✔ | ✔ | ✔ |
| Create, edit, complete, claim and assign tasks | ✔ | ✔ | — |
| Delete a task | any | only ones they created | — |
| Edit or delete the list, manage members | ✔ | — | — |

Only friends can be invited. Tasks can be assigned to the owner or an editor.

### Schedule sharing — `/api/schedule-shares`, `/api/schedules`

| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/api/schedule-shares` | Share your schedule with a friend |
| `GET` | `/api/schedule-shares/given` | People you share with |
| `GET` | `/api/schedule-shares/received` | People who share with you |
| `PATCH` | `/api/schedule-shares/{id}` | Change a share |
| `DELETE` | `/api/schedule-shares/{id}` | Revoke a share (owner) |
| `DELETE` | `/api/schedule-shares/received/{id}` | Stop viewing a shared schedule (viewer) |
| `GET` | `/api/schedules/{ownerId}/day?date=2026-12-01` | The owner's day (defaults to today) |
| `GET` | `/api/schedules/{ownerId}/week?start=2026-12-01` | Task counts for seven days |

```json
{ "viewerId": 7, "relation": "FAMILY", "scope": "SELECTED", "detailLevel": "BUSY_ONLY", "listIds": [3, 5] }
```

- `relation`: `FAMILY`, `FRIEND`, `PARTNER`, `OTHER` (a label only).
- `scope`: `ALL` non-private lists, or `SELECTED` with `listIds`.
- `detailLevel`: `FULL` (topics, task names, times, done state) or `BUSY_ONLY` (only time blocks named "Busy").

### Notifications — `/api/notification`

| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/api/notification/recent` | Your five most recent notifications |
| `GET` | `/api/notification/unread-count` | Number of unread notifications |
| `PATCH` | `/api/notification/{id}/read` | Mark as read |
| `PATCH` | `/api/notification/{id}/unread` | Mark as unread |
| `PATCH` | `/api/notification/read-all` | Mark all as read |
| `POST` | `/push-token` | Register the device's FCM token `{ "token": "..." }` |

Notifications are sent for to-do list and task changes, the daily reminder, friend requests, list invitations, task assignments, comments, completed shared tasks, removal from a list, and new schedule shares. Chat messages are pushed to offline users but not stored as notifications.

## Real-time Connection (WebSocket + STOMP)

Connect to `ws://<host>/ws` (production: `wss://gnad-todo.duckdns.org/ws`), or `/ws-sockjs` from a browser using SockJS, and send the access token on the STOMP `CONNECT` frame:

```text
CONNECT
accept-version:1.2
Authorization:Bearer <access_token>
```

| Direction | Destination | Purpose |
|---|---|---|
| Send | `/app/chat.send` | Send a chat message (same body as `POST /api/chat/messages`) |
| Send | `/app/chat.typing` | `{ "toUserId": 7, "typing": true }` |
| Send | `/app/chat.read` | `{ "conversationId": 3, "upToMessageId": 120 }` |
| Subscribe | `/user/queue/messages` | New, edited and deleted messages |
| Subscribe | `/user/queue/typing` | Typing indicators |
| Subscribe | `/user/queue/read-receipts` | Read receipts |
| Subscribe | `/user/queue/errors` | Errors for frames you sent |
| Subscribe | `/topic/lists/{listId}` | Live changes of a shared list (owner and members) |
| Subscribe | `/topic/schedules/{ownerId}` | "Schedule changed" pings (owner and viewers) |

The socket stays open after the 15-minute access token expires; reconnect with the new token after a refresh. The broker runs in memory, which suits a single server instance.

## Filtering and Pagination

List endpoints accept standard Spring pagination (`page`, `size`, `sort`) and one or more filter strings in the form:

```text
field:OPERATOR:value
```

The query parameter is `filters` for `/api/todo/me`, `/api/todo/user/{id}`, and `/api/task/todo/{id}`, and `filter` for `/api/project/me`. Multiple filters are combined with AND.

**Operators:** `EQ`, `NOT_EQ`, `CONTAINS`, `STARTS_WITH`, `ENDS_WITH`, `GT`, `GTE`, `LT`, `LTE`, `IS_NULL`, `IS_NOT_NULL` (case-insensitive).

**Allowed fields:**

| Resource | Fields |
|---|---|
| To-do list | `topic`, `startTime`, `numTask`, `numCompleteTask` |
| Task | `name`, `description`, `isDone`, `expectStart`, `expectEnd` |
| Project | `topic`, `description`, `startTime`, `expectEnd`, `numTask`, `numCompleteTask` |

Example:

```http
GET /api/task/todo/1?filters=isDone:EQ:false&filters=name:CONTAINS:spring&page=0&size=10&sort=expectStart,asc
```

An unknown field or malformed filter returns `400 Bad Request`.

## Response Format

Every response uses the same envelope:

```json
{
  "success": true,
  "data": { "id": 1 },
  "message": "Login successfully"
}
```

Paginated responses put the items and metadata inside `data`:

```json
{
  "success": true,
  "data": {
    "content": [],
    "meta": { "page": 0, "size": 10, "totalElements": 0, "totalPages": 0 }
  },
  "message": null
}
```

Errors use `success: false` with a message; validation errors include a field → message map in `data`. Typical status codes: `400` (validation / business rule), `401` (missing or invalid token), `403` (no permission, e.g. a viewer editing a task), `404` (not found, or a list you have no access to), `409` (conflict), `429` (rate limit reached).

## Typical Workflow

1. Register with `POST /api/auth/register` and log in with `POST /api/auth/login`.
2. Use the access token as a bearer token; refresh it with `POST /api/auth/refresh` when it expires. Register the device for push with `POST /push-token`.
3. Create a to-do list with `POST /api/todo/` — a reminder email is sent at midnight on its start day.
4. Add tasks with `POST /api/task`, optionally attach a private note with `POST /api/note/`, and mark them done with `PATCH /api/task/done/{id}`.
5. Add a friend with `POST /api/friends/requests`; once they accept, open the WebSocket and chat.
6. Invite the friend into a list with `POST /api/lists/{listId}/members`; after they accept, both of you can claim, assign, comment on and complete its tasks.
7. Share your day with family using `POST /api/schedule-shares`; they open `GET /api/schedules/{yourId}/day`.

## Deployment (AWS EC2)

The production API runs at **<https://gnad-todo.duckdns.org>**.

### Architecture

```text
Browser / frontend
      │  HTTPS 443 (HTTP 80 redirects to HTTPS)
      ▼
EC2 t3.small · Ubuntu 24.04 · ap-southeast-1 · Elastic IP
│
├── Nginx  (Let's Encrypt certificate for gnad-todo.duckdns.org)
│     │  proxy_pass → 127.0.0.1:8080
│     ▼
└── Docker Compose (private network)
      ├── app    ghcr.io/gnad0722/todo-app:latest  (Spring Boot, 127.0.0.1:8080 only)
      ├── db     PostgreSQL                        (not exposed)
      └── redis  Redis                             (not exposed)
```

| Item | Choice |
|---|---|
| Cloud | AWS Free plan (credits), region Asia Pacific (Singapore) `ap-southeast-1` |
| Server | EC2 `t3.small` (2 vCPU, 2 GB RAM), 20 GiB gp3, 2 GB swap |
| Public address | Elastic IP, with DuckDNS subdomain `gnad-todo.duckdns.org` |
| Security group | Inbound 22 (SSH, my IP), 80 and 443 (anywhere). Ports 8080, 5432 and 6379 stay closed. |
| Image registry | GitHub Container Registry (GHCR) |
| TLS | Let's Encrypt via Certbot, auto-renewed |
| Time zone | `Asia/Ho_Chi_Minh` on the host and in the containers, so the midnight reminder job runs at local time |

### 1. Build and push the image

The [Dockerfile](Dockerfile) is a two-stage build: Maven with JDK 25 builds the jar, and `eclipse-temurin:25-jre` runs it. Build it on your machine for the x86 server and push it to GHCR (the token needs the `write:packages` scope):

```bash
echo <GITHUB_TOKEN> | docker login ghcr.io -u gnad0722 --password-stdin
docker build --platform linux/amd64 -t ghcr.io/gnad0722/todo-app:latest .
docker push ghcr.io/gnad0722/todo-app:latest
```

> **Firebase key:** `FirebaseConfig` reads `firebase/service-account.json` from the classpath, so the file in `src/main/resources/firebase/` is copied into the image at build time. Keep the GHCR package **private** and run `docker login ghcr.io` on the server with a `read:packages` token. If the package is public, anyone can pull the image and extract the key.

### 2. Prepare the server

```bash
ssh -i todo-key.pem ubuntu@<ELASTIC_IP>

sudo apt update && sudo apt upgrade -y
sudo timedatectl set-timezone Asia/Ho_Chi_Minh

# Docker + Compose plugin
curl -fsSL https://get.docker.com | sudo sh
sudo usermod -aG docker ubuntu     # log out and back in afterwards

# 2 GB swap (Java + PostgreSQL + Redis on 2 GB of RAM)
sudo fallocate -l 2G /swapfile && sudo chmod 600 /swapfile
sudo mkswap /swapfile && sudo swapon /swapfile
echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
```

### 3. Run with Docker Compose

On the server, everything lives in `~/todo`. Secrets go in `~/todo/.env`, which is never committed:

```dotenv
POSTGRES_DB=todo
POSTGRES_USER=todo
POSTGRES_PASSWORD=<long-random-string>
MAIL_USERNAME=<gmail-address>
MAIL_PASSWORD=<gmail-app-password>
JWT_SECRET=<output of: openssl rand -base64 32>
WS_ALLOWED_ORIGINS=<frontend origin, e.g. https://gnad-todo.duckdns.org>
```

`~/todo/docker-compose.yml`:

```yaml
services:
  db:
    image: postgres:17
    restart: unless-stopped
    environment:
      POSTGRES_DB: ${POSTGRES_DB}
      POSTGRES_USER: ${POSTGRES_USER}
      POSTGRES_PASSWORD: ${POSTGRES_PASSWORD}
      TZ: Asia/Ho_Chi_Minh
    volumes:
      - pgdata:/var/lib/postgresql/data
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U ${POSTGRES_USER} -d ${POSTGRES_DB}"]
      interval: 10s
      retries: 5
    mem_limit: 384m

  redis:
    image: redis:7
    restart: unless-stopped
    mem_limit: 128m

  app:
    image: ghcr.io/gnad0722/todo-app:latest
    restart: unless-stopped
    depends_on:
      db:
        condition: service_healthy
      redis:
        condition: service_started
    environment:
      SPRING_DATASOURCE_URL: jdbc:postgresql://db:5432/${POSTGRES_DB}
      SPRING_DATASOURCE_USERNAME: ${POSTGRES_USER}
      SPRING_DATASOURCE_PASSWORD: ${POSTGRES_PASSWORD}
      SPRING_DATA_REDIS_HOST: redis
      SPRING_DATA_REDIS_PORT: 6379
      SPRING_DOCKER_COMPOSE_ENABLED: "false"
      MAIL_USERNAME: ${MAIL_USERNAME}
      MAIL_PASSWORD: ${MAIL_PASSWORD}
      JWT_SECRET: ${JWT_SECRET}
      WS_ALLOWED_ORIGINS: ${WS_ALLOWED_ORIGINS}
      SERVER_FORWARD_HEADERS_STRATEGY: framework
      TZ: Asia/Ho_Chi_Minh
      JAVA_TOOL_OPTIONS: "-Xmx768m"
    ports:
      - "127.0.0.1:8080:8080"

volumes:
  pgdata:
```

- Spring Boot maps environment variables onto properties (`SPRING_DATASOURCE_URL` → `spring.datasource.url`), so they override the local values in `application.yml`.
- The app publishes port 8080 on `127.0.0.1` only, so the internet reaches it through Nginx. The database and Redis are reachable only on the Compose network.
- `SPRING_DOCKER_COMPOSE_ENABLED=false` stops the `spring-boot-docker-compose` dependency from trying to start containers inside the app container.
- `-Xmx768m` and `mem_limit` keep Java and PostgreSQL within 2 GB of RAM.

```bash
cd ~/todo
docker compose pull
docker compose up -d
docker compose logs -f app        # wait for "Started ...Application"
curl -i http://localhost:8080/v3/api-docs
```

### 4. Domain, Nginx and HTTPS

1. On [duckdns.org](https://www.duckdns.org), point `gnad-todo` at the Elastic IP. Check it with `nslookup gnad-todo.duckdns.org`.
2. Install Nginx and Certbot:

   ```bash
   sudo apt install -y nginx certbot python3-certbot-nginx
   ```

3. Create `/etc/nginx/sites-available/todo`. The `Upgrade` / `Connection` headers are needed for the `/ws` WebSocket:

   ```nginx
   server {
       listen 80;
       server_name gnad-todo.duckdns.org;

       location / {
           proxy_pass http://127.0.0.1:8080;
           proxy_set_header Host $host;
           proxy_set_header X-Real-IP $remote_addr;
           proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
           proxy_set_header X-Forwarded-Proto $scheme;
       }

       location /ws {
           proxy_pass http://127.0.0.1:8080;
           proxy_http_version 1.1;
           proxy_set_header Upgrade $http_upgrade;
           proxy_set_header Connection "upgrade";
           proxy_set_header Host $host;
           proxy_read_timeout 3600s;
       }
   }
   ```

4. Enable the site and get the certificate:

   ```bash
   sudo ln -s /etc/nginx/sites-available/todo /etc/nginx/sites-enabled/
   sudo rm /etc/nginx/sites-enabled/default
   sudo nginx -t && sudo systemctl reload nginx
   sudo certbot --nginx -d gnad-todo.duckdns.org   # choose: redirect HTTP -> HTTPS
   sudo certbot renew --dry-run
   ```

### 5. Redeploy a new version (manual)

CI/CD is not set up for the backend yet. To ship a change, build and push the image again (step 1), then on the server:

```bash
cd ~/todo
docker compose pull app
docker compose up -d app
docker image prune -f
```

Automating this with GitHub Actions (build → push to GHCR → SSH into EC2 → `docker compose up -d app`) is on the roadmap.

### Operations

| Task | Command |
|---|---|
| Container status | `docker compose ps` |
| App logs | `docker compose logs --tail=200 app` |
| Memory / CPU | `docker stats`, `free -h` |
| Nginx errors | `sudo tail -f /var/log/nginx/error.log` |

Daily database backup at 02:00, keeping 7 days (`mkdir ~/backups`, then `crontab -e`):

```cron
0 2 * * * cd ~/todo && docker compose exec -T db pg_dump -U todo todo | gzip > ~/backups/todo-$(date +\%F).sql.gz && find ~/backups -mtime +7 -delete
```

**Cost:** the AWS Free plan pays for the server from credits (about $25 a month for `t3.small` + Elastic IP + 20 GB disk). A budget alert is set in Billing → Budgets. Stop the instance when it isn't needed. When the plan ends, terminate the instance, delete leftover EBS volumes and snapshots, and release the Elastic IP, which is billed even while the instance is stopped.

### Troubleshooting

| Symptom | Likely cause | Fix |
|---|---|---|
| `502 Bad Gateway` | App not running or still starting | `docker compose logs app`; Spring Boot takes 10–30 s to start |
| App killed or server freezes | Out of memory | Check swap with `free -h`, lower `-Xmx` |
| WebSocket fails, REST works | Missing upgrade headers, or origin not allowed | Check the `/ws` block in Nginx and `WS_ALLOWED_ORIGINS` |
| `denied` when pulling from GHCR | Server not logged in to the private package | `docker login ghcr.io` with a `read:packages` token |
| `exec format error` | Image built for ARM | Rebuild with `--platform linux/amd64` |
| Reminder emails at the wrong hour | Container running in UTC | Keep `TZ: Asia/Ho_Chi_Minh` in Compose |
| SSH times out | Your IP changed | Update the port 22 rule in the security group |

## License

No license has been chosen yet. Add a `LICENSE` file and update this section before publishing the project.
