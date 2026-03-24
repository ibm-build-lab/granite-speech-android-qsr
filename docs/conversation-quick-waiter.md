# Sample Restaurant Conversation - Quick Order

A streamlined conversation with two customers (Ellen and Mike) who know what they want. Minimal waiter interaction.

---

## The Conversation

**Jessica (waiter):** "Hey folks, ready to order?"

---

**Ellen:** "Yes! I'll have a large Coke, the cheeseburger with no pickles, and tater tots."

> *Expected:* `add_item` - Coca-Cola LG, Cheeseburger (no pickles), Tater Tots

---

**Jessica (waiter):** "Got it."

---

**Mark:** "I'll do a medium Dr. Pepper, the Super Deluxe Big Boy with extra mushrooms, and onion rings."

> *Expected:* `add_item` - Dr. Pepper MD, Super Deluxe Big Boy (extra mushrooms), Onion Rings

---

**Jessica (waiter):** "Anything else?"

---

**Ellen:** "Actually, add an apple pie for me."

> *Expected:* `add_item` - Apple Pie

---

**Mark:** "And I'll get a vanilla shake."

> *Expected:* `add_item` - Vanilla Shake

---

**Jessica (waiter):** "All right, that's everything?"

---

**Ellen:** "Yep, that's it."

> *Expected:* `none` - Confirmation

---

**Mark:** "We're good, thanks."

> *Expected:* `complete_order`

---

## Final Order Summary

| Customer | Item | Modifiers | Price |
|----------|------|-----------|-------|
| Ellen | Coca-Cola (LG) | | $2.00 |
| Ellen | Cheeseburger | No pickles | $2.40 |
| Ellen | Tater Tots | | $2.99 |
| Ellen | Apple Pie | | $3.50 |
| | | **Ellen Subtotal:** | **$10.89** |
| Mark | Dr. Pepper (MD) | | $1.50 |
| Mark | Super Deluxe Big Boy | Extra mushrooms | $4.89 |
| Mark | Onion Rings | | $1.00 |
| Mark | Vanilla Shake | | $4.97 |
| | | **Mike Subtotal:** | **$12.36** |
| | | | |
| | | **Order Total:** | **$23.25** |

---

## Test Transcript

Use this as a single transcript input for testing:

```
Ready to order?
Yes! I'll have a large Coke, the cheeseburger with no pickles, and tater tots.
Got it.
I'll do a medium Dr. Pepper, the Super Deluxe Big Boy with extra mushrooms, and onion rings.
Anything else?
Actually, add an apple pie for me.
And I'll get a vanilla shake.
All right, that's everything?
Yep, that's it.
We're good, thanks.
```

---

## Expected JSON Output

```json
{
  "action": "complete_order",
  "items": [
    {"product_id": "24005", "name": "Coca-Cola", "quantity": 1, "size": "LG"},
    {"product_id": "66110", "name": "Cheeseburger", "quantity": 1, "remove_modifiers": ["Pickles"]},
    {"product_id": "2003", "name": "Tater Tots", "quantity": 1},
    {"product_id": "24019", "name": "Dr. Pepper", "quantity": 1, "size": "MD"},
    {"product_id": "25013", "name": "Super Deluxe Big Boy", "quantity": 1, "extra_modifiers": ["Mushrooms"]},
    {"product_id": "2002", "name": "Onion Rings", "quantity": 1},
    {"product_id": "60110", "name": "Apple Pie", "quantity": 1},
    {"product_id": "4479", "name": "Vanilla Shake", "quantity": 1}
  ],
  "message": "Order complete: 2 drinks, 2 entrees, 2 sides, and 2 desserts. Total: 8 items."
}
```
