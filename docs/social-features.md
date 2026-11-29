# Friendship, Chat, Collaboration and Schedule Sharing

Four modules connect users with each other. Everything starts from **friendship**: you can only chat with, invite, or share your schedule with an accepted friend. Blocking someone ends all of it at once.

| Module | Package | What it does |
|---|---|---|
| Friendship | `module/Friendship` | Friend requests, friend list, blocking |
| Chat | `module/Chat` | 1-to-1 real-time chat between friends (STOMP over WebSocket, FCM when offline) |
| Collaboration | `module/Collaboration` | Share a to-do list or project with friends: roles, task assignment, comments, activity feed, live updates |
| Schedule Sharing | `module/ScheduleSharing` | Read-only view of your day for friends and family |
| Real-time infrastructure | `common/websocket` | STOMP endpoint, JWT authentication of sockets, topic access checks, presence |

All REST responses use the usual `{ success, data, message }` envelope and need `Authorization: Bearer <access token>`.

## 1. Friendship

| Method | Path | Body / query | Purpose |
|---|---|---|---|
| POST | `/api/friends/requests` | `{ "email" }` | Send a request (20 per hour). If that person already asked you, this accepts their request. |
| GET | `/api/friends/requests` | `?direction=incoming` (default) or `outgoing` | Pending requests |
| POST | `/api/friends/requests/{id}/accept` | | Accept (receiver only) |
| DELETE | `/api/friends/requests/{id}` | | Decline (receiver) or cancel (sender) |
| GET | `/api/friends` | `?page&size` | Friends, with an `online` flag |
| DELETE | `/api/friends/{friendId}` | | Unfriend |
| GET | `/api/friends/blocked` | | Users you blocked |
| POST | `/api/friends/{userId}/block` | | Block |
| DELETE | `/api/friends/{userId}/block` | | Unblock (you are no longer friends; send a new request) |

Table `friendship`: one row per pair, smaller id in `userLowId`. `status` is `PENDING`, `ACCEPTED` or `BLOCKED`. Declined, cancelled and removed friendships are deleted.

**Ending a friendship** publishes `FriendshipEndedEvent`:

- Unfriend: schedule shares in both directions are revoked. Memberships in shared lists stay; the owner decides.
- Block: the same, and both users are removed from each other's lists (their open tasks are unassigned).

## 2. Real-time connection (WebSocket + STOMP)

- Endpoint: `ws://<host>/ws` (plain WebSocket, for mobile apps) or `/ws-sockjs` (SockJS, for browsers).
- Send the access token in the STOMP `CONNECT` frame: `Authorization: Bearer <access token>`. The HTTP handshake itself is open; the token is checked on `CONNECT`.
- Clients send only to `/app/**`; sending to `/topic` or `/queue` is refused.
- Allowed origins: `app.websocket.allowed-origins` (env `WS_ALLOWED_ORIGINS`, default `*`).
- The access token expires after 15 minutes, but an open socket stays connected. Reconnect with a fresh token when the app refreshes it.

| Subscribe to | Receives |
|---|---|
| `/user/queue/messages` | New, edited and deleted chat messages (`ChatMessageDto`; upsert by `id`) |
| `/user/queue/typing` | `{ conversationId, fromUserId, typing }` |
| `/user/queue/read-receipts` | `{ conversationId, readerId, lastReadMessageId }` |
| `/user/queue/errors` | `{ message }` when a frame you sent was rejected |
| `/topic/lists/{listId}` | Live events of a shared list (owner and active members only) |
| `/topic/schedules/{ownerId}` | `{ ownerId, at }` "schedule changed, fetch it again" (owner and current viewers only) |

Access to `/topic/**` is checked on `SUBSCRIBE` and again on every outgoing message, so a removed member or revoked viewer stops receiving updates right away.

The in-memory broker is enough for one server instance. For several instances, switch `enableSimpleBroker` to `enableStompBrokerRelay` (RabbitMQ) in `WebSocketConfig`; clients need no change.

## 3. Chat

Friends only. A message is stored first, then pushed to both users' `/user/queue/messages` once the transaction commits. If the recipient has no open socket, an FCM push is sent instead (`type=CHAT_MESSAGE`, `screen=chat`, `conversationId`, `senderId`). Chat pushes are **not** stored in the notification list.

**STOMP (preferred):**

| Send to | Payload |
|---|---|
| `/app/chat.send` | `{ "toUserId": 7, "content": "Hi", "clientMessageId": "<uuid>" }` |
| `/app/chat.typing` | `{ "toUserId": 7, "typing": true }` |
| `/app/chat.read` | `{ "conversationId": 3, "upToMessageId": 120 }` (`upToMessageId` optional) |

Always send a new UUID as `clientMessageId`. A re-sent message with the same id is stored only once.

**REST:**

| Method | Path | Purpose |
|---|---|---|
| GET | `/api/chat/conversations?page&size` | Conversations, newest first, with last message, unread count, online flag |
| GET | `/api/chat/conversations/with/{friendId}` | Open (or create) the conversation with a friend |
| GET | `/api/chat/conversations/{id}/messages?before=<messageId>&size=30` | History, newest first (max 100 per page) |
| POST | `/api/chat/conversations/{id}/read` | `{ "upToMessageId"? }`, mark as read |
| GET | `/api/chat/unread-count` | Total unread messages |
| POST | `/api/chat/messages` | Send without a socket (same body as `chat.send`) |
| PATCH | `/api/chat/messages/{id}` | `{ "content" }`, edit your own message within 15 minutes |
| DELETE | `/api/chat/messages/{id}` | Delete your own message (soft delete: `deleted=true`, `content=null`) |

Limits: 2,000 characters per message, 30 messages per 10 seconds per user.

Tables: `conversation` (one per pair), `chat_message`, `conversation_read_state`.

## 4. Collaboration: shared to-do lists and projects

A project is a to-do list, so everything below works for both (use the project id as `listId`).

### Roles

| Action | Owner | Editor | Viewer |
|---|---|---|---|
| See list, tasks, comments, members, progress, activity | yes | yes | yes |
| Comment on tasks | yes | yes | yes |
| Create, edit, complete, claim, assign tasks | yes | yes | no |
| Delete a task | any | only ones they created | no |
| Edit list or project details, delete it | yes | no | no |
| Invite, remove members, change roles | yes | no | no |
| Leave | no | yes | yes |
| Read the task's private Note | yes | no | no |

Tasks can only be assigned to the owner or an editor. Turning an editor into a viewer, removing them, or them leaving unassigns their open tasks.

Errors: no access to the list at all returns `404` (ids are not revealed); a member without the permission gets `403`.

### Endpoints

| Method | Path | Body | Purpose |
|---|---|---|---|
| POST | `/api/lists/{listId}/members` | `{ "userIds": [7, 9], "role": "EDITOR" }` | Invite friends (owner) |
| GET | `/api/lists/{listId}/members` | | Owner and members, with assigned and completed task counts. Pending invitations are visible to the owner only. |
| PATCH | `/api/lists/{listId}/members/{userId}` | `{ "role": "VIEWER" }` | Change role (owner) |
| DELETE | `/api/lists/{listId}/members/{userId}` | | Remove a member (owner) |
| DELETE | `/api/lists/{listId}/members/me` | | Leave |
| GET | `/api/lists/invitations` | | My pending invitations |
| POST | `/api/lists/invitations/{id}/accept` | | Join |
| POST | `/api/lists/invitations/{id}/decline` | | Decline |
| GET | `/api/lists/shared-with-me?page&size` | | Lists and projects I am a member of |
| GET | `/api/lists/{listId}/activity?before=<id>&size=30` | | Activity feed, newest first |
| POST | `/api/task/{taskId}/claim` | | Assign an unassigned task to myself |
| PUT | `/api/task/{taskId}/assignee` | `{ "userId": 7 }` or `{ "userId": null }` | Assign or unassign |
| GET | `/api/task/assigned-to-me?page&size` | | My assigned tasks across lists |
| GET | `/api/task/{taskId}/comments?page&size` | | Comments, oldest first |
| POST | `/api/task/{taskId}/comments` | `{ "content" }` | Add a comment (max 2,000 characters) |
| PATCH | `/api/comments/{id}` | `{ "content" }` | Edit your comment |
| DELETE | `/api/comments/{id}` | | Delete your comment (the owner can delete any) |

The existing `/api/todo`, `/api/project` and `/api/task` endpoints keep their paths; they now check access through `ListAccessService`, so members can use them on shared lists. `TaskDto` gained `assigneeId`, `createdById`, `completedById` and `completedAt`. `ToDoResponseDto` gained `ownerId` and `isPrivate`.

### Live events

`/topic/lists/{listId}` receives `{ type, listId, actorId, taskId, detail, at }` for every change. `type` is one of `LIST_UPDATED`, `TASK_CREATED`, `TASK_UPDATED`, `TASK_COMPLETED`, `TASK_DELETED`, `TASK_ASSIGNED`, `TASK_UNASSIGNED`, `COMMENT_ADDED`, `COMMENT_UPDATED`, `COMMENT_DELETED`, `MEMBER_INVITED`, `MEMBER_JOINED`, `MEMBER_LEFT`, `MEMBER_REMOVED` or `MEMBER_ROLE_CHANGED`. `TASK_UPDATED` and comment edits or deletes are sent live but not stored in the feed.

The daily reminder (email plus in-app notification) also goes to active members of lists that start that day.

Tables: `list_member`, `task_comment`, `list_activity`. Rows are deleted by the database when their list or task is deleted.

## 5. Schedule sharing

The owner grants a friend a read-only view of their day. The viewer cannot change or comment on anything and never sees private notes.

| Setting | Values |
|---|---|
| `relation` | `FAMILY`, `FRIEND` (default), `PARTNER`, `OTHER`; a label only |
| `scope` | `ALL` (every non-private list) or `SELECTED` (`listIds`) |
| `detailLevel` | `FULL` (topics, task names, times, done state) or `BUSY_ONLY` (only time blocks named "Busy") |

A list with `isPrivate: true` (set it on `POST /api/todo/` or `PATCH /api/todo/{id}`) is never shown, even under `ALL`.

| Method | Path | Body / query | Purpose |
|---|---|---|---|
| POST | `/api/schedule-shares` | `{ "viewerId", "relation", "scope", "detailLevel", "listIds"? }` | Share with a friend |
| GET | `/api/schedule-shares/given` | | People I share with |
| GET | `/api/schedule-shares/received` | | People who share with me |
| PATCH | `/api/schedule-shares/{id}` | any of the fields above | Change a share |
| DELETE | `/api/schedule-shares/{id}` | | Revoke (owner) |
| DELETE | `/api/schedule-shares/received/{id}` | | Stop viewing (viewer) |
| GET | `/api/schedules/{ownerId}/day` | `?date=2026-11-30` (default today) | The owner's day |
| GET | `/api/schedules/{ownerId}/week` | `?start=2026-11-30` (default today) | Seven days of task counts |

The day view lists every visible task whose `expectStart` to `expectEnd` overlaps that date, sorted by start time and grouped by list. A task with no end time counts only on its start day and has `anytime: true`. Under `BUSY_ONLY`, all items are in one group named "Busy" with `taskId` and `done` set to `null`. Owners can call these endpoints for their own id and see everything, including private lists.

Times are the stored `LocalDateTime` values with no time zone, and `date` is matched against them directly.

Tables: `schedule_share`, `schedule_share_list`.

## 6. New notification types

| `MessageType` | Sent to | When | Stored |
|---|---|---|---|
| `FRIEND_REQUEST_RECEIVED` | Receiver | Request sent | yes |
| `FRIEND_REQUEST_ACCEPTED` | Requester | Request accepted | yes |
| `CHAT_MESSAGE` | Recipient with no open socket | New message | no, push only |
| `LIST_INVITATION` | Invitee | Invited | yes |
| `TASK_ASSIGNED` | Assignee | Assigned by someone else | yes |
| `TASK_COMMENTED` | Task creator and assignee | New comment by someone else | yes |
| `SHARED_TASK_COMPLETED` | Owner and whoever assigned the task | Someone else completes it | yes |
| `REMOVED_FROM_LIST` | Removed member | Owner removes them | yes |
| `SCHEDULE_SHARED` | Viewer | Share granted | yes |

Every push now carries a `data` map with `type`, `screen` (`chat`, `friend-requests`, `friends`, `list-invitations`, `task`, `shared-lists`, `schedule`; default `todo-list`) and the related ids (`conversationId`, `listId`, `taskId`, `ownerId`, …), so the app can open the right screen.

## 7. Configuration

Secrets are no longer in `application.yml`. Set them as environment variables, or copy `.env.example` to `.env` in the project root (git-ignored):

| Variable | Purpose |
|---|---|
| `DB_USERNAME`, `DB_PASSWORD` | PostgreSQL |
| `MAIL_USERNAME`, `MAIL_PASSWORD` | Gmail account and app password |
| `JWT_SECRET` | Base64 HMAC key for access tokens |
| `WS_ALLOWED_ORIGINS` | Origins allowed to open `/ws` |
