# Sample Restaurant Conversation - Waiter Service

A natural conversation flow with three customers (James, Austin, and Mark) ordering from a waiter at CAB Kiosk restaurant.

---

## The Conversation

**Jessica (waiter):** "Hey folks, welcome to CAB Kiosk! I'm Jessica, I'll be taking care of you today. Can I start you off with some drinks?"

---

**James:** "Yeah, I'll do a Coke. Large."

> *Expected:* `add_item` - Coca-Cola LG (24005) - $2.00

---

**Jessica (waiter):** "Large Coke, got it!"

---

**Austin:** "What do you have on tap? Any beers?"

> *Expected:* `none` - Beer not available, list drink options

---

**Jessica (waiter):** "Sorry, we don't serve alcohol here. But we've got Coke, Diet Coke, Sprite, Dr. Pepper, Surge, Root Beer. Also have some great shakes if you want something different."

---

**Austin:** "Ah, no worries. I'll just do a Dr. Pepper then. Medium is fine."

> *Expected:* `add_item` - Dr. Pepper MD (24019) - $1.50

---

**Jessica (waiter):** "Medium Dr. Pepper, you got it."

---

**Mark:** "Um, can I just get a water for now?"

> *Expected:* `none` - Water not available

---

**Jessica (waiter):** "We actually don't have bottled water, sorry about that. I can get you a Sprite or something light if you want?"

---

**Mark:** "That's fine, small Sprite works."

> *Expected:* `add_item` - Sprite SM (24016) - $1.50

---

**Jessica (waiter):** "Perfect. I'll get those drinks in and give you a few minutes to look at the menu. Any questions, just holler."

---

*[Jessica (waiter) returns with drinks]*

---

**Jessica (waiter):** "All right, here we go. Large Coke, medium Dr. Pepper, small Sprite. You folks ready to order or need another minute?"

---

**James:** "I think we're ready. I'm gonna go with the cheeseburger."

> *Expected:* `add_item` - Cheeseburger (66110) - $2.40

---

**Jessica (waiter):** "Classic choice. Comes with ketchup, mustard, and pickles. That work for you?"

---

**James:** "Actually, hold the pickles. And can I get extra ketchup?"

> *Expected:* `modify_item` - Cheeseburger, remove: Pickles, extra: Ketchup

---

**Jessica (waiter):** "No pickles, extra ketchup. Done."

---

**Austin:** "What do you recommend? I'm pretty hungry."

> *Expected:* `none` - Provide recommendation

---

**Jessica (waiter):** "If you're hungry, the Super Deluxe Big Boy is the way to go. It's a beast. Two patties, comes loaded with lettuce, tomato, onion, pickles. People love it."

---

**Austin:** "Yeah, that sounds good. I'll do that."

> *Expected:* `add_item` - Super Deluxe Big Boy (25013) - $4.89

---

**Jessica (waiter):** "Nice. Want any extras on there? We got mushrooms, banana peppers, bunch of sauces."

---

**Austin:** "Oh yeah, throw some mushrooms on there. And what sauces you got?"

> *Expected:* `modify_item` - Super Deluxe Big Boy, add: Mushrooms

---

**Jessica (waiter):** "We got ketchup, mustard, mayo, BBQ, buffalo, steak sauce, chipotle, and our special sauce."

---

**Austin:** "Chipotle sounds good. Add that."

> *Expected:* `modify_item` - Super Deluxe Big Boy, add: Chipotle Sauce

---

**Jessica (waiter):** "Mushrooms and chipotle. You want to keep the onion on there or no?"

---

**Austin:** "Nah, actually take the onion off. Not a fan."

> *Expected:* `modify_item` - Super Deluxe Big Boy, remove: Onion

---

**Jessica (waiter):** "No onion, got it. And for you?"

---

**Mark:** "I'm thinking chicken. What chicken stuff do you have?"

> *Expected:* `none` - List chicken options

---

**Jessica (waiter):** "We got the 2 piece fried chicken, 5 piece tenders, spicy chicken sandwich, and popcorn chicken. The tenders are really popular."

---

**Mark:** "Let me get the tenders then."

> *Expected:* `add_item` - 5 Piece Tenders (66115) - $5.79

---

**Jessica (waiter):** "Five piece tenders, coming up. Anything else?"

---

**Mark:** "Yeah, is the clam chowder any good?"

> *Expected:* `none` - Question about menu item

---

**Jessica (waiter):** "It's solid, yeah. Nice and creamy. Want a cup?"

---

**Mark:** "Sure, I'll try it."

> *Expected:* `add_item` - Clam Chowder (33304) - $1.60

---

**Jessica (waiter):** "You got it. Any sides for the table? Tots, onion rings, cheese fries, mozzarella sticks?"

---

**James:** "Ooh, tater tots for me."

> *Expected:* `add_item` - Tater Tots (2003) - $2.99

---

**Austin:** "I'll do onion rings."

> *Expected:* `add_item` - Onion Rings (2002) - $1.00

---

**Mark:** "Let's split some mozz sticks too."

> *Expected:* `add_item` - 4pc Mozzarella Sticks (45020) - $2.60

---

**Jessica (waiter):** "Tots, onion rings, mozz sticks. Perfect. Anything else right now?"

---

**Austin:** "Actually yeah, can I get a vanilla shake? Those look good."

> *Expected:* `add_item` - Vanilla Shake (4479) - $4.97

---

**Jessica (waiter):** "Vanilla shake, absolutely."

---

**James:** "I'll probably want dessert later. You got apple pie?"

> *Expected:* `none` - Question, not an order

---

**Jessica (waiter):** "Yep, we've got apple pie. I can bring it out with your meal or after, your call."

---

**James:** "Let's do it with the meal actually. Add an apple pie."

> *Expected:* `add_item` - Apple Pie (60110) - $3.50

---

**Jessica (waiter):** "Apple pie, got it. All right, let me read this back real quick. Large Coke, cheeseburger no pickles extra ketchup, tater tots, apple pie for you..."

---

**James:** "Yep."

> *Expected:* `none` - Confirmation, not an order

---

**Jessica (waiter):** "Medium Dr. Pepper, Super Deluxe Big Boy with mushrooms and chipotle, no onion, onion rings, vanilla shake..."

---

**Austin:** "That's right."

> *Expected:* `none` - Confirmation

---

**Jessica (waiter):** "And small Sprite, five piece tenders, clam chowder, and mozz sticks for the table."

---

**Mark:** "Perfect."

> *Expected:* `none` - Confirmation

---

**Jessica (waiter):** "Awesome. I'll get this in. Should be about ten minutes."

---

**James:** "Thanks man."

> *Expected:* `complete_order`

---

## Final Order Summary

| Customer | Item | Modifiers | Price |
|----------|------|-----------|-------|
| James | Coca-Cola (LG) | | $2.00 |
| James | Cheeseburger | No pickles, extra ketchup | $2.40 |
| James | Tater Tots | | $2.99 |
| James | Apple Pie | | $3.50 |
| | | **James Subtotal:** | **$10.89** |
| Austin | Dr. Pepper (MD) | | $1.50 |
| Austin | Super Deluxe Big Boy | Add mushrooms, chipotle sauce, no onion | $4.89 |
| Austin | Onion Rings | | $1.00 |
| Austin | Vanilla Shake | | $4.97 |
| | | **Austin Subtotal:** | **$12.36** |
| Mark | Sprite (SM) | | $1.50 |
| Mark | 5 Piece Tenders | | $5.79 |
| Mark | Clam Chowder | | $1.60 |
| Mark | 4pc Mozzarella Sticks | | $2.60 |
| | | **Mark Subtotal:** | **$11.49** |
| | | | |
| | | **Order Total:** | **$34.74** |

---

## Key Differences from Kiosk Conversation

| Aspect | Kiosk | Waiter |
|--------|-------|--------|
| **Greeting** | Generic welcome | Personal intro with name |
| **Flow** | Customer-driven | Waiter guides the conversation |
| **Recommendations** | Only when asked | Proactively offered |
| **Upselling** | Minimal | Natural ("Any sides for the table?") |
| **Modifier discussion** | Customer specifies | Waiter asks and confirms |
| **Order confirmation** | Immediate per item | Read-back at the end |
| **Pace** | Quick, transactional | Conversational, relaxed |
| **Unavailable items** | System response | Apologetic, offers alternatives |

---

## Conversation Patterns Demonstrated

1. **Drinks first:** Waiter takes drink order before food
2. **Unavailable items handled personally:** "Sorry about that" vs system message
3. **Proactive recommendations:** "If you're hungry, the Super Deluxe Big Boy..."
4. **Guided modifiers:** Waiter asks about extras and sauces
5. **Table-wide questions:** "Any sides for the table?"
6. **Future intent vs order:** "I'll probably want dessert later" (question, not order)
7. **Order read-back:** Waiter confirms entire order at end
8. **Confirmations aren't orders:** "Yep", "That's right", "Perfect" = `none`
9. **Natural completion:** "Thanks man" signals end of ordering
10. **Small talk woven in:** Comments about food quality, timing estimates
