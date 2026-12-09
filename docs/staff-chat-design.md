# Staff Chat — Design Specification

> Internal messaging between Front Desk and Manager staff. Desktop only.
> Companion skill: `.agents/skills/staff-chat/SKILL.md`.

## 1. Purpose

Give Front Desk and Manager a shared, persistent channel for shift handover
notes, guest issues, and quick coordination without leaving the console. Messages
are stored in MySQL (`staff_chat_messages`) and visible to both roles.

## 2. Users & permissions

- Roles: `FRONT_DESK`, `MANAGER`.
- Nav placement: "GUEST MESSAGES" group → "Staff chat".
- Badge shows unread messages since last open.

## 3. Layout (current)

```
┌──────────────────────────────────────────────────────┐
│  Staff chat                                           │
│  Front desk and manager messages                      │
│  status: "12 messages"               [Refresh]       │
├──────────────────────────────────────────────────────┤
│                                                       │
│   ┌─avatar─┐  Name                                 │
│   │  AB    │  message text                          │
│   └────────┘  10:42 AM                               │
│                                                       │
│                                    ┌──────────────┐  │
│                                    │ my message   │  │
│                                    └──────────────┘  │
│                                    10:43 AM           │
│                                                       │
├──────────────────────────────────────────────────────┤
│  [ Type a message to the team…            ] [Send]   │
└──────────────────────────────────────────────────────┘
```

## 4. Visual language

- Theme: lagoon ink nav, warm paper canvas, burnt-coral accent (see `Theme.java`).
- Self messages: right-aligned, accent (`Theme.ACCENT`) bubble, white text.
- Others: left-aligned, surface (`Theme.SURFACE`) bubble with border, dark text,
  avatar circle in `Theme.ACCENT_SOFT` / `Theme.ACCENT_DARK` initials.
- Sender name above bubble in `Theme.MUTED`, bold, 11px.
- Timestamp below bubble in `Theme.FAINT`, 10px.
- Max bubble width: `min(460, viewport*2/3)`, floor 220.

## 5. States

| State | Trigger | Copy |
|---|---|---|
| Loading | open / refresh | "Loading…" |
| Empty | no rows | "No messages yet. Start the conversation." |
| Populated | rows | "N message(s)" |
| Error | DB failure | "Messages could not be loaded. Check the database and press Refresh." |

Errors are non-modal (status line only) because the panel polls in background.

## 6. Behaviour

- Poll every 30s (`Timer`); stop on window close.
- Enter submits; Send button submits; Refresh manual.
- F5 refreshes current screen.
- Auto-scroll to bottom after render.
- Input clears only after successful send.

## 7. Badges

- Nav badge counts messages from others with `createdAt` after `staffChatSeen`.
- Opening the screen sets `staffChatSeen = now` and clears badge.

## 8. Proposed refinements (backlog)

1. Date separators between days ("Today", "Yesterday", "Mon 9 Dec").
2. Group consecutive messages from one sender (hide repeated avatar/name).
3. Typing indicator.
4. Read receipts / "seen".
5. Search by sender or keyword.
6. Configurable poll interval.

## 9. Accessibility

- Placeholder text on input; focus returns after send.
- No stack traces to user; log via `java.util.logging`.
- Keyboard: Enter sends.

## 10. Files

- `src/main/java/com/sergis/resort/ui/StaffChatPanel.java`
- `src/main/java/com/sergis/resort/ui/MessageBubble.java`
- `src/main/java/com/sergis/resort/ui/Theme.java`
- `src/main/java/com/sergis/resort/service/StaffChatService.java`
- `src/main/java/com/sergis/resort/repo/JdbcStaffChatRepository.java`