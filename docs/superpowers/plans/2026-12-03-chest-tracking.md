# Chest Tracking Implementation Plan

**Goal:** count marked containers in ResourceTracker (MC 26.3) and show raw materials as a tree.
**Spec:** docs/superpowers/specs/2026-12-03-chest-tracking-design.md
**Execution:** inline in one session.

## Constraints
Client only. No double counting. Containers are not counted until marked. Existing lists must survive.

## Review Focus
Corrupt chest file; double chest counted once; same key re-saved replaces, not adds; same coordinates on another server or dimension; different seed hash behind one proxy address; nothing forgotten just because the block is absent.

## Tasks
- [x] 1. Concrete rule: `RecipeIndex.fromJson` adds `<color>_concrete` from 1 `<color>_concrete_powder`, 16 colors. Test: 12000 black concrete gives 6000 sand, 6000 gravel, 1500 black dye.
- [x] 2. `inventory/ChestStore`: `put(key, Map<String, Long>)`, `remove(key)`, `contains(key)`, `totals()`, `load(Path)`, `save(Path)`. Pure Java and Gson. Corrupt file is kept as `.bak`.
- [ ] 3. Container screen button and snapshots; add `totals()` to stock in `CraftingRuntime.update`. Needs a Minecraft build.
- [ ] 4. HUD tree under each goal. Needs a Minecraft build.
