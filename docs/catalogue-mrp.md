# Real MRPs for the demo catalogue (p69)

Read from store listings on 19 Dec 2026. MRP is the printed price where the page shows one; where a page shows a
single price with no discount, that price is the MRP. MRPs differ a little by city, batch and store, so each row
names the one listing used. Price-point packs (₹10, ₹20) are the printed price on the pack.

| Item | Pack | MRP ₹ | Listing |
| --- | --- | --- | --- |
| Good Day | ₹10 pack | 10 | price-point pack |
| Good Day Cashew | 200 g | 40 | Blinkit |
| Maggi Masala | 70 g | 15 | Zepto |
| Maggi Masala | 280 g (4-pack) | 60 | Zepto, Blinkit |
| Vim bar | 125 g | 10 | Apollo Pharmacy |
| Vim bar | 300 g | 30 | Apollo Pharmacy |
| Surf Excel bar | 95 g | 10 | Apollo Pharmacy |
| Surf Excel Easy Wash | 500 g | 64 | BigBasket |
| Kurkure Masala Munch | 75 g | 20 | Blinkit |
| Amul Taaza milk | 500 ml | 27 | BigBasket |
| Tata Salt | 1 kg | 32 | Tata Nutrikorner (brand store) |
| Parachute coconut oil | 100 ml | 36 | BigBasket |
| Dettol Original soap | 75 g | 40 | BigBasket |
| Lifebuoy Total soap | 125 g | 42 | BigBasket |
| English Oven sandwich bread | 400 g | 45 | Blinkit |
| Tata Tea Premium | 100 g | 45 | Blinkit |
| Mother Dairy dahi | 400 g | 50 | BigBasket |
| Haldiram's Aloo Bhujia | 200 g | 60 | BigBasket |
| Amul Butter | 100 g | 66 | BigBasket, Zepto |
| Kissan Mixed Fruit Jam | 200 g | 90 | Zepto, Blinkit |
| MDH Chana Masala | 100 g | 92 | Zepto |
| Everest Garam Masala | 100 g | 115 | BigBasket, Amazon |
| India Gate Basmati (Dubar) | 1 kg | 167 | BigBasket |
| Fortune Soya Health oil | 1 L | 190 | Blinkit |
| Tata Sampann Toor Dal | 1 kg | 199 | BigBasket |
| Harpic Original | 1 L | 245 | Zepto, Blinkit |
| Horlicks Classic Malt | 500 g | 259 | Horlicks (brand store) |
| Aashirvaad Atta | 5 kg | 306 | BigBasket |

## How often two customers' items tie

`python -m evals.catalogue_clash --n 2000` (two customers, 2 to 6 items between them, cheap items bought more often,
first payment checked by the real checksum). "One by one": every item said on its own, so nothing but prices tells
the customers apart. "One sentence each": each customer says their items together.

| Catalogue | Items | Ties, one by one | Ties, one sentence each |
| --- | --- | --- | --- |
| Main today | 18 | 45.9% | 12.0% |
| Real MRPs | 18 | 31.1% | 7.0% |
| Real MRPs | 24 | 23.1% | 4.5% |
| Real MRPs, without the extra ₹10 singles | 28 | 17.7% | 4.3% |
| Real MRPs, all | 31 | 24.1% | 4.0% |

No catalogue ever gave a single wrong reading. A tie is a basket choice for the owner (p69), never a guess. Equal
totals between two customers (both ₹20) can't be split by price at all; only timing or the speaker can.
