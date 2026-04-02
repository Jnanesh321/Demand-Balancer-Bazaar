# DemandBalancer Wiki

## What it does
DemandBalancer is a **ShopGUIPlus-only demand balancer**. It:
1. Records **successful** ShopGUIPlus transactions (BUY / SELL / SELL_ALL) into hourly buckets (per item).
2. Every hour computes a demand trend and updates a per-item **multiplier**.
3. Applies that multiplier back to ShopGUIPlus prices automatically.

## Commands
- `/demandbalancer info <item>`
  - shows the current multiplier and the last-hour recorded buys/sells for that item
- `/demandbalancer list [n]`
  - prints the top multipliers (default `n=10`)
- `/demandbalancer forceupdate`
  - runs the balancing job immediately (admin)
- `/demandbalancer reload`
  - reloads `config.yml` and `demand-data.yml` (admin)
- `/demandbalancer debug <on|off>`
  - toggles debug logging (admin)

## Integration details
### Transaction ingestion
- Uses reflection to register against `ShopPreTransactionEvent`.
- It checks the transaction result type for `SUCCESS` and then reads:
  - `shopAction` (BUY / SELL / SELL_ALL)
  - `amount`
  - `ShopItem` id (or falls back to the item `Material` name)

### Base price source
- Base prices come from ShopGUIPlus shop definitions:
  - `plugins/ShopGUIPlus/shops/*.yml`
- For each shop item key under `items:`, it reads `buyPrice`.

### Item ID normalization (important)
- Both base prices and runtime item IDs are normalized by:
  - lowercasing
  - removing `_`

If your ShopGUIPlus shop keys don’t match the in-game item IDs after normalization, the plugin may not find base prices for that item.

## Pricing formula
- `finalBuyPrice = baseBuyPrice * multiplier`
- `finalSellPrice = finalBuyPrice * sell-price-factor`

## Configuration & data files
- Config: `plugins/DemandBalancer/config.yml`
- Persistent data:
  - `plugins/DemandBalancer/demand-data.yml`
  - contains `buckets` (hourly buys/sells) and `multipliers` (current per-item multiplier)

Set `debug: true` to log the trend + multiplier updates and each price write.
