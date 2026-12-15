# Demo: Seasonal rates (client walkthrough)

Use this as a short, focused demo of how seasonal and promotional rates work.
Run it as a **Manager** so the Rooms tab and the Seasonal rates button are visible.

## What a seasonal rate is

A seasonal rate is a percentage adjustment to a room's nightly rate for a date
range. A positive value is a peak surcharge (for example +25% at Holy Week). A
negative value is a promotion (for example -10%). The adjustment is applied
per night, so a stay that spans a peak period pays the peak price only on the
peak nights. A rule can apply to one room or to all rooms. A room-specific
rule always beats an all-rooms rule for the same night.

The price is locked at booking time. A rule added, changed or deleted later
never changes the price of a stay that was already booked.

## Before the demo

1. Sign in as a Manager.
2. Open the **Rooms** tab. Note the base nightly rate of one room, for example
   **Room 101** at **2,500.00** per night.
3. (Optional) Load the demo data so sample rooms and stays exist:
   `mysql -u root -p sergis_resort < sql/seed_demo.sql`

## Step-by-step demo

### 1. Open the seasonal rates dialog

1. On the **Rooms** tab, click **Seasonal rates…**.
2. The dialog shows the list of existing rules (empty at first) and a form at
   the top.

**Talking point:** this is where a Manager sets peak, holiday and promo
pricing. Front Desk staff do not see this button.

### 2. Add a peak-season rule

1. In **Name**, type `Holy Week peak`.
2. In **Applies to**, choose **All rooms**.
3. In **From**, choose a date 20 days from today.
4. In **To**, choose a date 28 days from today.
5. In **Adjust**, type `25`.
6. Click **Add rule**.

The rule appears in the table as `+25%`, scope `All rooms`, with the chosen
dates.

**Talking point:** the **To** date is the day the guest checks out. The last
night covered is the day before **To**. So this rule covers 8 nights.

### 3. Show the price change on a new booking

1. Open the **Reservations** tab and click **New reservation**.
2. Pick any guest (or create one).
3. Pick dates entirely inside the peak range, for example day 21 to day 24
   (3 nights). Select **Room 101**.
4. Read the summary: subtotal is `2,500 × 3 × 1.25 = 9,375.00`.
5. Save the booking and note the total on the row.

### 4. Show the normal price outside the peak range

1. Create a second booking for the same room and the same number of nights, but
   with dates entirely outside the peak range.
2. Read the summary: subtotal is `2,500 × 3 = 7,500.00`.

**Talking point:** the same room costs more on peak nights and the normal price
on ordinary nights. The system prices each night on its own.

### 5. Show that a stay spanning the boundary is split

1. Create a booking from 2 days before the peak range to 2 days inside it.
2. The subtotal is the sum of the normal nights and the peak nights, not one
   flat rate for the whole stay.

**Talking point:** a guest who arrives just before Holy Week pays the normal
rate for the first nights and the peak rate only for the nights inside the
range.

### 6. Show that sold prices do not change

1. Note the total of the peak booking saved in step 3.
2. Reopen **Seasonal rates…** and delete the `Holy Week peak` rule (or change
   it to `+50`).
3. Reopen the booking from step 3 and read the total. It is still `9,375.00`.

**Talking point:** confirmed and checked-in stays keep the price they were sold
at. A rate change affects only new bookings.

### 7. Show a room-specific rule beating an all-rooms rule

1. Add a second rule: name `Villa promo`, applies to one room (for example
   **Villa Sergi**), any date range, adjustment `-10`.
2. Create a booking for **Villa Sergi** inside that range.
3. The subtotal uses `-10%`, not any all-rooms rule that also covers those
   nights.

**Talking point:** a rule made for one room always wins over a rule made for
all rooms. This lets you run a promo on one cottage while the rest stay at
peak price.

### 8. Clean up

1. Delete the demo rules you added, or leave them for the client to explore.
2. Close the dialog.

## Key rules to state

- Adjustment is a percentage of the room's base nightly rate.
- Positive = peak surcharge. Negative = promotion.
- Each night is priced on its own, so a stay can mix normal and peak nights.
- A room-specific rule beats an all-rooms rule for the same night.
- Existing bookings keep the price they were sold at.
- Only Managers can add, edit or delete rate rules.

## What the client should check

- The **Seasonal rates…** button is visible only to Managers.
- The booking dialog summary updates the subtotal as the dates change.
- A booking saved before a rate change keeps its original total.
