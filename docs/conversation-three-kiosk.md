# Sample Restaurant Conversation

A natural conversation flow with three customers (Alex, Sam, and Jordan) ordering at CAB Kiosk.

---

## The Conversation

**Kiosk:** "Welcome to CAB Kiosk! What can I get for you today?"

---

**Alex:** "Hey, yeah, um, I'll have a cheeseburger."

> *Expected:* `add_item` - Cheeseburger (66110) - $2.40

---

**Kiosk:** "One Cheeseburger added to your order!"

---

**Alex:** "Oh wait, can you make that with no pickles? And extra ketchup."

> *Expected:* `modify_item` - Cheeseburger, remove: Pickles, extra: Ketchup

---

**Kiosk:** "Got it! Cheeseburger with no pickles and extra ketchup."

---

**Sam:** "I'm gonna do the Super Deluxe Big Boy."

> *Expected:* `add_item` - Super Deluxe Big Boy (25013) - $4.89

---

**Kiosk:** "One Super Deluxe Big Boy added!"

---

**Sam:** "Can I get mushrooms on that? And the chipotle sauce."

> *Expected:* `modify_item` - Super Deluxe Big Boy, add: Mushrooms, Chipotle Sauce

---

**Kiosk:** "Added mushrooms and chipotle sauce to your Super Deluxe Big Boy!"

---

**Jordan:** "Hmm, what's good here? I'm not sure what to get."

> *Expected:* `none` - Provide recommendations without adding items

---

**Kiosk:** "Our Super Deluxe Big Boy is popular! Or try our 5 Piece Tenders if you're in the mood for chicken. What sounds good to you?"

---

**Jordan:** "Yeah, let me get the tenders."

> *Expected:* `add_item` - 5 Piece Tenders (66115) - $5.79

---

**Kiosk:** "5 Piece Tenders added to your order!"

---

**Alex:** "I need a drink too. Large Coke."

> *Expected:* `add_item` - Coca-Cola LG (24005) - $2.00

---

**Kiosk:** "Large Coca-Cola added!"

---

**Sam:** "Let me get a Dr. Pepper. Medium."

> *Expected:* `add_item` - Dr. Pepper MD (24019) - $1.50

---

**Kiosk:** "Medium Dr. Pepper added to your order!"

---

**Jordan:** "Do you guys have any soups?"

> *Expected:* `none` - List available soups

---

**Kiosk:** "Yes! We have Broccoli Cheese Soup for $1.60 and Clam Chowder for $1.60. Would you like one?"

---

**Jordan:** "Oh nice, I'll take the clam chowder."

> *Expected:* `add_item` - Clam Chowder (33304) - $1.60

---

**Kiosk:** "Clam Chowder added!"

---

**Alex:** "You know what, throw in some tater tots too."

> *Expected:* `add_item` - Tater Tots (2003) - $2.99

---

**Kiosk:** "Tater Tots added to your order!"

---

**Sam:** "I want onion rings. And a vanilla shake."

> *Expected:* `add_item` - Onion Rings (2002) - $1.00, Vanilla Shake (4479) - $4.97

---

**Kiosk:** "Onion Rings and Vanilla Shake added!"

---

**Jordan:** "Can I just get a water?"

> *Expected:* `none` - Water not available, suggest alternatives

---

**Kiosk:** "Sorry, we don't have water on our menu. We have Coca-Cola, Diet Coke, Sprite, Dr. Pepper, Surge, and Root Beer. Would you like one of those instead?"

---

**Jordan:** "Ah okay, just a small Sprite then."

> *Expected:* `add_item` - Sprite SM (24016) - $1.50

---

**Kiosk:** "Small Sprite added!"

---

**Sam:** "Actually, hold on. Take the onion off my burger. I forgot I don't like raw onion."

> *Expected:* `modify_item` - Super Deluxe Big Boy, remove: Onion

---

**Kiosk:** "No problem! Removed onion from your Super Deluxe Big Boy."

---

**Alex:** "Let me also get an apple pie for dessert."

> *Expected:* `add_item` - Apple Pie (60110) - $3.50

---

**Kiosk:** "Apple Pie added to your order!"

---

**Jordan:** "Oh, and the mozzarella sticks. Can't forget those."

> *Expected:* `add_item` - 4pc Mozzarella Sticks (45020) - $2.60

---

**Kiosk:** "4pc Mozzarella Sticks added!"

---

**Sam:** "All right I think we're good."

> *Expected:* `none` - Conversational, no specific item mentioned

---

**Kiosk:** "Great! Would you like to complete your order?"

---

**Alex:** "Yeah, that's everything."

> *Expected:* `complete_order`

---

**Kiosk:** "Great! Your order is complete. Proceeding to checkout."

---

## Final Order Summary

| Customer | Item | Modifiers | Price |
|----------|------|-----------|-------|
| Alex | Cheeseburger | No pickles, extra ketchup | $2.40 |
| Alex | Coca-Cola (LG) | | $2.00 |
| Alex | Tater Tots | | $2.99 |
| Alex | Apple Pie | | $3.50 |
| | | **Alex Subtotal:** | **$10.89** |
| Sam | Super Deluxe Big Boy | Add mushrooms, chipotle sauce, no onion | $4.89 |
| Sam | Dr. Pepper (MD) | | $1.50 |
| Sam | Onion Rings | | $1.00 |
| Sam | Vanilla Shake | | $4.97 |
| | | **Sam Subtotal:** | **$12.36** |
| Jordan | 5 Piece Tenders | | $5.79 |
| Jordan | Clam Chowder | | $1.60 |
| Jordan | Sprite (SM) | | $1.50 |
| Jordan | 4pc Mozzarella Sticks | | $2.60 |
| | | **Jordan Subtotal:** | **$11.49** |
| | | | |
| | | **Order Total:** | **$34.74** |

---

## Conversation Patterns Demonstrated

1. **Simple orders:** "I'll have a cheeseburger"
2. **Modifications after ordering:** "Can you make that with no pickles?"
3. **Multiple modifiers:** "mushrooms and chipotle sauce"
4. **Browsing/uncertain:** "I'm not sure what to get"
5. **Questions about menu:** "Do you guys have any soups?"
6. **Unavailable items:** "Can I just get a water?"
7. **Drink sizes:** "Large Coke", "Medium Dr. Pepper", "small Sprite"
8. **Casual language:** "throw in some tater tots", "let me get"
9. **Order changes:** "Take the onion off my burger"
10. **Multiple items at once:** "onion rings and a vanilla shake"
11. **Conversational completion:** "All right I think we're good" (should NOT complete order)
12. **Explicit completion:** "Yeah, that's everything" (completes order)
