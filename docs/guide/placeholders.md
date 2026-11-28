# Placeholders

LandClaimPlugin supports both **internal placeholders** (used in messages and menus) and **PlaceholderAPI** (for external integrations).

## 1. Internal Placeholders
These placeholders are used within `messages.yml` and GUI configuration files. 

::: warning Context Specific
Internal placeholders are **not global**. They only work in specific messages where that data is available. For example, `<time>` only works in PvP-related messages.
:::

### Common Variables
| Placeholder | Description | Context |
| :--- | :--- | :--- |
| `<owner>` | Name of the claim owner | Most claim-related messages |
| `<player>` | Name of the target player | Invites, admin commands |
| `<name>` | Name of the claim or warp | Warp/Rename messages |
| `<count>` | Number of chunks/items | Bulk actions |
| `<limit>` | Max limit | Limit reached messages |

### Message-Specific Variables
| Placeholder | Description | Found In |
| :--- | :--- | :--- |
| `<world>`, `<x>`, `<z>` | Location coordinates | Wand, Claim List |
| `<id>` | Internal Claim ID | Admin Claim Info |
| `<uuid>` | Player's Unique ID | Admin Claim Info |
| `<time>`, `<seconds>` | Remaining time/cooldown | PvP, Unstuck |
| `<gap>` | Required distance | Gap protection messages |
| `<players>` | List of trusted players | Claim Info |

---

## 2. PlaceholderAPI (Global)
Unlike internal placeholders, these can be used **anywhere** on your server (Tab, Scoreboard, etc.) via [PlaceholderAPI](https://www.spigotmc.org/resources/placeholderapi.6245/).

**Identifier:** `landclaim`

### Claim Data (Current Location)
These return data based on where the player is currently standing.

| Placeholder | Description |
| :--- | :--- |
| `%landclaim_owner%` | Name of the claim owner (legacy colored) |
| `%landclaim_owner_plain%` | Plain name of the claim owner (no color codes) |
| `%landclaim_owner_minimessage%` | MiniMessage-formatted name of the claim owner |
| `%landclaim_owner_uuid%` | UUID of the claim owner |
| `%landclaim_name%` | The custom name of the claim (legacy colored) |
| `%landclaim_name_plain%` | Plain custom name of the claim (no color codes) |
| `%landclaim_name_minimessage%` | MiniMessage-formatted custom name of the claim |
| `%landclaim_color%` | Hex color of the claim (`#RRGGBB` or empty) |
| `%landclaim_role%` | Your role (**Owner**, **Member**, **Visitor**, or custom role) |
| `%landclaim_members%` | Number of members in the claim |
| `%landclaim_allies%` | Number of allies in the claim |
| `%landclaim_warps%` | Number of warps in the claim |
| `%landclaim_banned%` | Number of banned players in the claim |
| `%landclaim_size%` | Total chunks in the current claim |
| `%landclaim_pvp%` | PvP status (**Enabled**/**Disabled**) |
| `%landclaim_is_claimed%` | Check if chunk is claimed (**Yes**/**No**) |
| `%landclaim_in_own_claim%` | Check if standing in your own claim (**Yes**/**No**) |
| `%landclaim_is_member%` | Check if owner/member of the claim (**Yes**/**No**) |
| `%landclaim_is_trusted%` | Check if trusted in the claim (**Yes**/**No**) |
| `%landclaim_is_ally%` | Check if allied with the claim (**Yes**/**No**) |
| `%landclaim_is_banned%` | Check if banned from the claim (**Yes**/**No**) |
| `%landclaim_world%` | Current world name |
| `%landclaim_x%`, `%landclaim_z%` | Your current coordinates |

### Player Status & Active Profile
These return data about the player's own profile and limits (ideal for Scoreboards and TAB).

| Placeholder | Description |
| :--- | :--- |
| `%landclaim_profile%` | Name of your active profile (legacy colored) |
| `%landclaim_profile_plain%` | Plain name of your active profile |
| `%landclaim_profile_minimessage%` | MiniMessage-formatted name of your active profile |
| `%landclaim_profile_color%` | Hex color of your active profile |
| `%landclaim_profile_members%` | Number of members in your active profile |
| `%landclaim_profile_roles%` | Number of custom roles in your active profile |
| `%landclaim_profile_allies%` | Number of allies in your active profile |
| `%landclaim_profile_warps%` | Number of warps in your active profile |
| `%landclaim_profile_pvp%` | PvP status of your active profile (**Enabled**/**Disabled**) |
| `%landclaim_chunks%` / `%landclaim_chunks_used%` | Chunks used in your active profile |
| `%landclaim_total_chunks%` | Total chunks claimed across all your profiles |
| `%landclaim_limit%` / `%landclaim_chunks_max%` | Your total chunk claim limit |
| `%landclaim_limit_formatted%` | Claim limit (`Unlimited` for admins) |
| `%landclaim_chunks_remaining%` / `%landclaim_remaining_chunks%` | Remaining chunks you can claim |
| `%landclaim_bonus_blocks%` | Your bonus claim blocks |
| `%landclaim_profiles_count%` | Number of profiles you own |
| `%landclaim_profiles_max%` | Maximum profiles allowed |
| `%landclaim_auto_claim%` | Auto-claim toggle (**Enabled**/**Disabled**) |
| `%landclaim_auto_unclaim%` | Auto-unclaim toggle (**Enabled**/**Disabled**) |

### Relational Placeholders (TAB / Nametags)
Compare two players (viewer and target) in plugins like **TAB**.

| Placeholder | Description |
| :--- | :--- |
| `%rel_landclaim_relation%` | Relation to viewer (**Self**, **Member**, **Ally**, **Trusted**, **Banned**, **Neutral**) |
| `%rel_landclaim_is_ally%` | Whether target is an ally (**Yes**/**No**) |
| `%rel_landclaim_is_member%` | Whether target is a member/owner (**Yes**/**No**) |
| `%rel_landclaim_is_trusted%` | Whether target is trusted (**Yes**/**No**) |
| `%rel_landclaim_is_banned%` | Whether target is banned (**Yes**/**No**) |
| `%rel_landclaim_same_claim%` | Whether both players are standing in the same claim (**Yes**/**No**) |

### Utility
| Placeholder | Description |
| :--- | :--- |
| `%landclaim_message:<key>%` | Fetches any raw string from `messages.yml` |

### MiniPlaceholders
If **MiniPlaceholders** is installed, all `landclaim` placeholders above are also available as MiniMessage tags (for example `<landclaim_owner>`, `<landclaim_chunks>`, `<landclaim_limit_formatted>`, `<landclaim_message:prefix>`) and relational tags (`<rel_landclaim_relation>`).

---

## Placeholder Format Compatibility
All internal placeholders support both bracket styles interchangeably in configuration files:
*   `<owner>` is the same as `{owner}`
*   `<limit>` is the same as `{limit}`

---

## 3. Claim Limits, Slots and Economy (Global)

These placeholders return data about claim limits, custom roles, members, warps, and the cost of buying additional slots.

**Identifier:** `claimplugin`

| Placeholder | Description |
| :--- | :--- |
| `%claimplugin_claims_current%` | Number of chunks claimed by the player |
| `%claimplugin_claims_max%` | Maximum chunk limit for the player |
| `%claimplugin_cost_next_claim%` | Cost of the next chunk |
| `%claimplugin_roles_current%` | Number of custom roles in active profile |
| `%claimplugin_roles_max%` | Maximum custom roles limit for active profile |
| `%claimplugin_cost_next_role_slot%` | Cost to buy an additional custom role slot |
| `%claimplugin_members_current%` | Number of members in active profile |
| `%claimplugin_members_max%` | Maximum members limit for active profile |
| `%claimplugin_cost_next_member_slot%` | Cost to buy an additional member slot |
| `%claimplugin_warps_current%` | Number of warps in active profile |
| `%claimplugin_warps_max%` | Maximum warps limit for active profile |
| `%claimplugin_cost_next_warp_slot%` | Cost to buy an additional warp slot |
