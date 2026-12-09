# Front-Desk Chat — Design Specification

> Guest conversations handled by Front Desk / Manager. Two surfaces: the portal
> floating widget (guest) and the desktop inbox (staff). Companion skill:
> `.agents/skills/front-desk-chat/SKILL.md`.

## 1. Purpose

Let guests reach the resort through the website, get instant answers from the
bot, and be handed to a human when needed. Staff triage, read, and reply from
the console. Conversations persist in MySQL and are shared between portal and
desktop.

## 2. Surfaces

- **Guest (portal):** floating chat widget (`portal/public/index.html`).
- **Staff (desktop):** `ChatPanel` inbox under "GUEST MESSAGES" → "Chat".

## 3. Desktop inbox layout

```
┌──────────────────────────────────────────────────────────────────────┐
│  Chat                                                                │
│  N conversations waiting                                             │
│  status: "Select a conversation to read and reply."     [Refresh]     │
├────────────────────────┬─────────────────────────────────────────────┤
│ Conversations          │ Messages                                     │
│ (waiting first)        │                                              │
│ ┌──────────────────┐   │   avatar  Guest name                         │
│ │ #12  Guest       │   │   bubble …                                   │
│ │ last msg preview │   │   10:42                                      │
│ │ Waiting · 10:42  │   │                                              │
│ └──────────────────┘   │   ──────── AI (bot) ────────                │
│                        │                                              │
│                        │                          [my reply] 10:43    │
│                        │                                              │
├────────────────────────┴─────────────────────────────────────────────┤
│  [ Type your reply and press Send…                       ] [Send]    │
└──────────────────────────────────────────────────────────────────────┘
```

- Split pane weight 0.45 / 0.55, divider ~420px.
- List columns: `#`, `Guest`, `Last message`, `Status`, `Updated`.
- Last-message cell: 48-char preview + ellipsis + tooltip.
- Thread: guest (left, surface), AI (left, "(AI)"), staff (right, accent).

## 4. Triage (target, enhancement 3.3)

- Filters: Waiting / Mine / All.
- "Assign to me"; row lock to prevent double reply.
- Sort: priority desc, then age asc.
- Show handoff_reason + priority as badge/colour.

Priority: payment/booking problem = 2, group event = 1, else 0.
Handoff reasons: explicit human/agent/front-desk request, or 3rd miss
(`repeated_misunderstanding`).

## 5. Portal widget layout

```
┌──────────────────────────────────┐
│  [S] Sergi's Assistant   ● online│  header
│                                  │
│  AI  Hello, welcome…             │  messages
│                                  │
│  [ quick reply ] [ quick reply ]  │  quick starters
│                                  │
│  [ Type your message…      ][→]  │  input
└──────────────────────────────────┘
        floating button (bottom-right, badge)
```

- Floating button bottom-right with unread badge.
- Panel `role="dialog"`, `aria-label="Chat with Sergi's Assistant"`.
- Header: avatar "S", status dot + "AI assistant online", title.
- Messages: `.message.ai` / `.message.user` with avatar + bubble + time.
- Quick replies above input; input form required text + send.

## 6. Bot handoff copy

On handoff, tell the guest the SLA ("reply within N minutes during
08:00–20:00") and that messages are saved. Show CSAT prompt after resolution
when `chat_csat_enabled`.

## 7. Visual language

- Desktop: `Theme` tokens (lagoon ink, warm paper, burnt coral).
- Portal: CSS custom properties in `:root`; mobile-first breakpoints
  375 / 768 / 1024 / 1440.

## 8. States (desktop inbox)

| State | Copy |
|---|---|
| No conversations | "No conversations waiting for a reply." |
| Selected | thread loaded, reply enabled |
| Unselected | "Select a conversation first." on send |
| Stale selection | clear pane if selected leaves waiting list |

## 9. States (portal widget)

- Open/closed via floating button and close button.
- Guided messages (from booking widget) stored without AI reply.
- Handoff shows SLA + saved-messages note.
- CSAT payload after resolution.

## 10. Accessibility

- Desktop: focus, Enter sends, tooltips on truncated cells.
- Portal: `aria-label`, `aria-expanded`, `aria-controls`, focus states,
  `prefers-reduced-motion`, WCAG AA contrast, skip-to-content.

## 11. Proposed refinements (backlog)

1. Assignment filters + "Assign to me" (3.3).
2. Real-time staff replies via Socket.io, polling fallback (3.4).
3. Priority colour coding + SLA countdown in inbox.
4. Typing indicator + delivery status in portal widget.
5. Mobile-responsive portal widget (bottom sheet on small screens).

## 12. Files

- `src/main/java/com/sergis/resort/ui/ChatPanel.java`
- `src/main/java/com/sergis/resort/ui/MessageBubble.java`
- `src/main/java/com/sergis/resort/ui/Theme.java`
- `portal/public/index.html` (chat widget markup)
- `portal/public/style.css` (chat-widget styles)
- `portal/public/app.js` (chat behaviour)
- `portal/src/socket/chat.js` (transport)
- `portal/src/chat/dialogue.js` (bot)