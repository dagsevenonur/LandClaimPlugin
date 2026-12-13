# Database Documentation

## Supported Backends

| Backend | Class | Default |
|---------|-------|---------|
| SQLite | `SQLiteDatabase` | ✅ Yes |
| MySQL/MariaDB | `MySQLDatabase` | Optional |

Configuration: `config.yml` → `database.type` (`SQLITE`, `MYSQL`, or `MARIADB`)

## Connection Pooling & TLS

MySQL/MariaDB connections use **HikariCP** with configurable pool settings:
- `maximumPoolSize` (default: 10)
- `minimumIdle` (default: 2)
- `connectionTimeout` (default: 30000ms)
- `useSSL` (default: `false` — set `true` for TLS-enforced remote databases)

## Schema

All tables use a configurable prefix (default: `lc_`).

### `lc_claim_profiles`

Primary table for claim profile metadata (supports both single-profile and multi-profile modes).

| Column | Type | Constraints | Description |
|--------|------|-------------|-------------|
| `owner_id` | VARCHAR(36) | PRIMARY KEY | Unique profile UUID (`profileId`) |
| `real_owner_id` | VARCHAR(36) | NULLABLE, INDEX | Actual owning player's UUID |
| `name` | VARCHAR(64) | NOT NULL | Claim display name |
| `owner_alias` | VARCHAR(64) | NULLABLE | Admin-configured custom owner alias |
| `claim_color` | VARCHAR(16) | NULLABLE | Hex color (e.g., `#00FF00`) |
| `vis_mode` | VARCHAR(32) | DEFAULT `'DISPLAY_ENTITY'` | Visualization mode |
| `title_enabled` | BOOLEAN | DEFAULT FALSE | Entry/exit title toggle |
| `enter_title` | VARCHAR(255) | NULLABLE | MiniMessage enter title |
| `leave_title` | VARCHAR(255) | NULLABLE | MiniMessage leave title |
| `enter_title_mode` | VARCHAR(16) | DEFAULT `'TITLE'` | `TITLE` or `SUBTITLE` |
| `leave_title_mode` | VARCHAR(16) | DEFAULT `'SUBTITLE'` | `TITLE` or `SUBTITLE` |
| `pvp_enabled` | BOOLEAN | DEFAULT FALSE | Per-claim PvP state |
| `pvp_timer_end` | BIGINT | DEFAULT 0 | Temporary PvP expiration epoch (ms) |
| `bonus_role_slots` | INT | DEFAULT 0 | Purchased bonus custom role slots |
| `bonus_member_slots` | INT | DEFAULT 0 | Purchased bonus member slots |
| `bonus_warp_slots` | INT | DEFAULT 0 | Purchased bonus warp slots |
| `stone_world` | VARCHAR(64) | NULLABLE | Claim Stone world name |
| `stone_x`, `stone_y`, `stone_z` | INT | DEFAULT 0 | Claim Stone block coordinates |
| `stone_material` | VARCHAR(64) | DEFAULT `'LODESTONE'` | Claim Stone block material |

### `lc_claimed_chunks`

Stores all claimed chunk positions.

| Column | Type | Constraints | Description |
|--------|------|-------------|-------------|
| `chunk_id` | VARCHAR(128) | PRIMARY KEY | Format: `world:x:z` |
| `owner_id` | VARCHAR(36) | NOT NULL, INDEX | FK → `claim_profiles.owner_id` |

### `lc_profile_roles`

Custom roles defined per profile.

| Column | Type | Constraints | Description |
|--------|------|-------------|-------------|
| `id` | VARCHAR(36) | PRIMARY KEY | Role UUID |
| `owner_id` | VARCHAR(36) | NOT NULL, INDEX | FK → `claim_profiles.owner_id` |
| `name` | VARCHAR(64) | NOT NULL | Role name (case-insensitive key) |
| `priority` | INT | NOT NULL | Lower = higher priority |
| `flags` | TEXT | NOT NULL | Comma-separated uppercase permission flags |

### `lc_profile_trusted_players`

Per-player permission overrides.

| Column | Type | Constraints | Description |
|--------|------|-------------|-------------|
| `owner_id` | VARCHAR(36) | NOT NULL | FK → `claim_profiles.owner_id` |
| `player_id` | VARCHAR(36) | NOT NULL, INDEX | Trusted player's UUID |
| `flags` | TEXT | NOT NULL | Comma-separated uppercase permission flags |
| | | PRIMARY KEY (owner_id, player_id) | |

### `lc_profile_visitor_flags`

Base permission layer for all non-members.

| Column | Type | Constraints | Description |
|--------|------|-------------|-------------|
| `owner_id` | VARCHAR(36) | NOT NULL | FK → `claim_profiles.owner_id` |
| `flag` | VARCHAR(64) | NOT NULL | Permission flag name |
| | | PRIMARY KEY (owner_id, flag) | |

### `lc_profile_member_roles`

Player-to-role assignments within a profile.

| Column | Type | Constraints | Description |
|--------|------|-------------|-------------|
| `owner_id` | VARCHAR(36) | NOT NULL | FK → `claim_profiles.owner_id` |
| `player_id` | VARCHAR(36) | NOT NULL, INDEX | Member's UUID |
| `role_name` | VARCHAR(64) | NOT NULL | Assigned role name |
| | | PRIMARY KEY (owner_id, player_id) | |

### `lc_profile_ally_flags`

Allied claim relationships with per-ally permissions.

| Column | Type | Constraints | Description |
|--------|------|-------------|-------------|
| `owner_id` | VARCHAR(36) | NOT NULL | FK → `claim_profiles.owner_id` |
| `ally_id` | VARCHAR(36) | NOT NULL | Allied profile UUID |
| `flags` | TEXT | NOT NULL | Comma-separated uppercase permission flags |
| | | PRIMARY KEY (owner_id, ally_id) | |

### `lc_profile_banned_players`

Hard entry and interaction bans per profile.

| Column | Type | Constraints | Description |
|--------|------|-------------|-------------|
| `owner_id` | VARCHAR(36) | NOT NULL | FK → `claim_profiles.owner_id` |
| `player_id` | VARCHAR(36) | NOT NULL, INDEX | Banned player's UUID |
| `banned_at` | BIGINT | NOT NULL DEFAULT 0 | Ban creation epoch (ms) |
| | | PRIMARY KEY (owner_id, player_id) | |

### `lc_players`

Player preference and quota data.

| Column | Type | Constraints | Description |
|--------|------|-------------|-------------|
| `uuid` | VARCHAR(36) | PRIMARY KEY | Player's UUID |
| `auto_claim` | BOOLEAN | DEFAULT FALSE | Auto-claim toggle |
| `auto_unclaim` | BOOLEAN | DEFAULT FALSE | Auto-unclaim toggle |
| `vis_mode` | VARCHAR(32) | DEFAULT `'DEFAULT'` | Preferred visualization |
| `bonus_claim_blocks` | INT | DEFAULT 0 | Bonus claim limit |
| `decay_exempt` | BOOLEAN | DEFAULT FALSE | Inactivity decay exemption toggle |
| `active_profile_id` | VARCHAR(36) | NULLABLE | Currently active profile UUID |

### `lc_warps`

Warp teleport points.

| Column | Type | Constraints | Description |
|--------|------|-------------|-------------|
| `owner_id` | VARCHAR(36) | NOT NULL | Profile UUID |
| `name` | VARCHAR(64) | NOT NULL | Warp name (lowercase) |
| `world` | VARCHAR(64) | NOT NULL | World name |
| `x`, `y`, `z` | DOUBLE | NOT NULL | Coordinates |
| `yaw`, `pitch` | FLOAT | NOT NULL | Rotation |
| `icon` | VARCHAR(64) | NOT NULL | Material name for icon |
| `is_public` | BOOLEAN | NOT NULL DEFAULT FALSE, INDEX | Public warp visibility |
| | | PRIMARY KEY (owner_id, name) | |

### `lc_farmers` & `lc_farmer_items`

Claim Farmer NPC state and stored item counts.

| Table | Columns | Constraints |
|-------|---------|-------------|
| `lc_farmers` | `profile_id`, `enabled`, `level`, `world`, `x`, `y`, `z`, `yaw`, `pitch` | PRIMARY KEY (`profile_id`) |
| `lc_farmer_items` | `profile_id`, `material`, `amount` | PRIMARY KEY (`profile_id`, `material`) |

## DAO Architecture

```
ProfileDao (interface)  ──► SQLProfileDao
PlayerDao  (interface)  ──► SQLPlayerDao
WarpDao    (interface)  ──► SQLWarpDao
FarmerDao  (interface)  ──► SQLFarmerDao
```

All DAO operations execute on `DatabaseManager`'s tracked executor pool (1 thread for SQLite, 4 threads for MySQL/MariaDB), which is cleanly drained during `onDisable()` before HikariCP shuts down.

## Startup Loading & Save Strategy

- **Bulk Startup Load:** `SQLProfileDao.getAllProfiles()` loads all profiles and all 7 child tables in exactly **8 SQL queries** regardless of profile count.
- **Per-Profile Serialized Writes:** Every `saveProfile()` / `deleteProfile()` is queued in a per-profile FIFO queue with automatic coalescing of consecutive saves, eliminating MySQL deadlocks and out-of-order overwrites.
- **Differential Child Sync:** `claimed_chunks` applies exact add/remove deltas, unchanged child tables are skipped completely, and `banned_at` timestamps are preserved across updates.

## Cross-Server Sync (Redis)

When Redis is enabled, cache invalidation messages include a per-server `serverId` (suppressing self-echo):

```
Publish → landclaim:sync → "<serverId>|INVALIDATE_PROFILE:<profile_uuid>"
```

Peer servers reload the updated profile from the database and atomically reconcile both `profileCache` and the spatial chunk index.
