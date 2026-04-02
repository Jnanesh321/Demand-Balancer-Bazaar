# DemandBalancer (ShopGUIPlus Demand Balancer)

DemandBalancer is a **ShopGUIPlus-only** demand balancer that:
1. Records **successful** ShopGUIPlus transactions (BUY / SELL / SELL_ALL) into hourly buckets.
2. Every hour computes a demand trend per item.
3. Applies an item-specific **multiplier** to ShopGUIPlus prices by rewriting ShopGUIPlus `buyPrice` / `sellPrice`.

This replaces the older Bazaar-style “command suite + market cycle” behavior.

## Requirements
- `ShopGUIPlus` (soft dependency). If ShopGUIPlus is missing, DemandBalancer disables its bridge (no ingest, no price writes).
- `Vault`: **not required**.

## Installation
1. Drop the plugin jar into your server’s `plugins/` folder.
2. Ensure ShopGUIPlus is installed and has a `shops/` directory with item `buyPrice` values (ShopGUIPlus base prices are used).
3. Start the server.
4. The plugin will create data at: `plugins/DemandBalancer/demand-data.yml` after trades occur.

## How pricing works
- **Base prices** are loaded from `plugins/ShopGUIPlus/shops/*.yml`:
  - For each shop item key under `items:`, read `buyPrice`.
- **Final prices** written into ShopGUIPlus:
  - `buyPrice = baseBuyPrice * multiplier`
  - `sellPrice = buyPrice * sell-price-factor`

## Configuration (`config.yml`)
The defaults in your repo support:
- `interval-minutes` (default `60`): how often the hourly task runs
- `history-hours` (default `24`): how far back to compute the trend average
- `sensitivity` (default `1.6`): how strongly trend affects multiplier changes
- `max-change-percent` (default `12.0`): per-task cap for multiplier movement
- `min-multiplier` / `max-multiplier`: clamp multiplier bounds
- `sell-price-factor` (default `0.80`)
- `debug` (default `false`)

## Data & persistence
- `plugins/DemandBalancer/demand-data.yml`
  - `buckets`: per-item `{epochHour -> {buys, sells}}`
  - `multipliers`: per-item current multiplier

## Commands / API
DemandBalancer now registers the following in-game commands:

- `/demandbalancer info <item>`: show current multiplier and last-hour buys/sells for an item
- `/demandbalancer list [n]`: list the highest multipliers (default `n=10`)
- `/demandbalancer forceupdate`: run balancing immediately
- `/demandbalancer reload`: reload config + demand data
- `/demandbalancer debug <on|off>`: toggle debug logging
