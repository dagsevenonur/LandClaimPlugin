# LandClaimPlugin — A'dan Z'ye Proje Bilgilendirme Raporu 

**Sürüm:** `3.4.0`  
**Geliştirici / Paket:** `com.github.synkfr:LandClaimPlugin` (`org.ayosynk.landClaimPlugin`)  
**Hedef Platform:** Paper 1.21+ / 26.2+ & Folia (`folia-supported: true`)  
**Java Sürümü:** Java 25  
**Lisans / Depo:** [synkfr/LandClaimPlugin](https://github.com/synkfr/LandClaimPlugin)  

---

## 1. Proje Özeti ve Amaç

**LandClaimPlugin**, Paper ve Folia tabanlı Minecraft sunucuları için geliştirilmiş, **chunk (16×16 blok) bazlı gelişmiş arazi koruma ve bölge yönetim eklentisidir**. Oyuncuların kendi arazi profillerini (`ClaimProfile`) oluşturmasına, roller ve ince ayarlı izin bayraklarıyla (flags) üyeleri yönetmesine, müttefiklikler kurmasına, yasaklamalar (ban) uygulamasına, ışınlanma noktaları (warp) belirlemesine ve arazilerini canlı harita eklentileri üzerinde görselleştirmesine olanak tanır.

Proje ayrıca **VitePress** tabanlı bir dokümantasyon sitesini (`docs/`), **GitHub Actions** CI/CD iş akışlarını (`.github/workflows/maven.yml`, `deploy.yml`) ve harici eklentiler (ör. `LandClaimPlugin-Economy`) için kapsamlı bir **Geliştirici API'sini (`LandClaimAPI`)** barındırır.

---

## 2. Teknoloji Yığını ve Bağımlılıklar (`pom.xml` & `package.json`)

| Bileşen | Teknoloji / Kütüphane | Sürüm | Kullanım Amacı |
| :--- | :--- | :--- | :--- |
| **Sunucu API** | `io.papermc.paper:paper-api` | `26.3.build.40-alpha` | Çekirdek Paper & Folia API (`provided`) |
| **Konfigürasyon** | `eu.okaeri:okaeri-configs-yaml-bukkit` & `serdes-bukkit` | `6.1.0-beta.1` | Tip güvenli YAML yapılandırma ve yerelleştirme (`lib.okaeri`) |
| **Komut Çatısı** | `org.incendo:cloud-paper` | `2.0.1` | Asenkron/Bölge destekli komut yürütme ve Brigadier seçici desteği (`lib.cloud`) |
| **Veritabanı Havuzu** | `com.zaxxer:HikariCP` | `5.1.0` | SQLite, MySQL ve MariaDB bağlantı havuzu (`lib.hikari`) |
| **Önbellekleme** | `com.github.ben-manes.caffeine:caffeine` | `3.1.8` | Yüksek hızlı bellek içi profil ve oyuncu önbelleği (`lib.caffeine`) |
| **Sunucular Arası Senkronizasyon** | `redis.clients:jedis` | `5.1.0` | Proxy ağları için Redis Pub/Sub önbellek geçersiz kılma (`lib.jedis`) |
| **Telemetri** | `org.bstats:bstats-bukkit` | `3.0.2` | Anonim kullanım metrikleri (Plugin ID: `28407`) |
| **Harita Entegrasyonları** | BlueMap (`2.7.8`), Dynmap (`3.7-beta-6`), Squaremap (`1.3.11`), Pl3xMap (`1.21.5-527`) | `provided` | Web haritasında arazi poligon çizimi |
| **Savaş & Koruma Hook'ları** | WorldGuard (`7.0.9`), DeluxeCombat (`1.5.1`), PvPManager (`4.0.4`), EternalCombat (`2.4.0`), CombatLogX | `provided` | Bölge çakışma kontrolü ve combat-tag PvP bypass |
| **Yer Tutucular** | PlaceholderAPI | `2.11.6` | `%landclaim_*%` ve `%claimplugin_*%` yer tutucuları |
| **Dokümantasyon** | VitePress (`^1.6.4`) & Vue (`^3.5.34`) | `devDependencies` | `docs/` altındaki statik dokümantasyon sitesi |

> **Not:** `maven-shade-plugin` (`3.6.0`) ile Okaeri, HikariCP, Caffeine, Jedis, Cloud ve bStats kütüphaneleri `org.ayosynk.landClaimPlugin.lib.*` / `.bstats` altına relocate edilerek sürüm çakışmaları önlenir.

---

## 3. Mimari ve Dizin Yapısı

Ana giriş noktası [`LandClaimPlugin.java`](file:///c:/Users/onurc/Desktop/LandClaim/src/main/java/org/ayosynk/landClaimPlugin/LandClaimPlugin.java) sınıfıdır. Eklenti, sorumlulukları ayrılmış yönetici (Manager) katmanları üzerinden çalışır:

```text
src/main/java/org/ayosynk/landClaimPlugin/
├── LandClaimPlugin.java          # Yaşam döngüsü (onLoad, onEnable, onDisable) & API delegasyonu
├── api/                          # Genel API (LandClaimAPI, LandClaimAPIImpl) ve Bukkit Event'leri
│   └── event/                    # 11 adet özel Claim/Warp eventi
├── commands/                     # Cloud tabanlı modüler komut grupları ve öneri sağlayıcıları
├── config/                       # Okaeri tabanlı PluginConfig, MessagesConfig ve 23 menü config'i
│   └── menus/                    # Her GUI ekranı için ayrı YAML yapılandırma sınıfları
├── db/                           # Database, DatabaseManager, SQLite/MySQL ve DAO katmanı
├── exceptions/                   # CombatBlockedException
├── gui/                          # Envanter GUI ekranları (27 GUI) ve özel GUI çatısı
│   └── framework/                # CustomGui, PaginatedGui, GuiItem, GuiListener, SlotDefinition
├── hooks/                        # Üçüncü parti eklenti entegrasyonları
│   ├── combat/                   # DeluxeCombat, EternalCombat, PvPManager, CombatHook
│   ├── map/                      # BlueMap, Dynmap, Squaremap, Pl3xMap
│   ├── papi/                     # LandClaimExpansion & ClaimPluginExpansion
│   └── wg/                       # WorldGuardHook (allow-land-claims özel bayrağı)
├── listeners/                    # Çekirdek olay dinleyicileri ve 8 adet koruma dinleyicisi
│   └── protections/              # Block, Entity, Explosion, Interact, Item, Piston, PvP, Vehicle
├── managers/                     # İş mantığı yöneticileri (15 yönetici sınıfı)
├── map/                          # Elde tutulan minimap için TerritoryMapRenderer (128x128)
├── migration/                    # V1LegacyMigrator (V1 YAML -> V2 SQL otomatik geçişi)
├── models/                       # Veri modelleri (ClaimProfile, ClaimPlayer, ChunkPosition, Role, Warp, Edge, BlockPermission)
└── util/                         # FoliaScheduler, GeyserHelper, GeyserFormHelper
```

### Yaşam Döngüsü Akışı (`onLoad` -> `onEnable` -> `onDisable`)
1. **`onLoad()`:** WorldGuard yüklüyse `WorldGuardHook.onLoad()` çağrılarak `allow-land-claims` özel bayrağı kaydedilir.
2. **`onEnable()`:**
   - bStats metrikleri (`28407`) başlatılır.
   - `V1LegacyMigrator.preConfigCleanup()` ile eski V1 YAML dosyaları yedeklenir/temizlenir.
   - `ConfigManager` ile ana config, mesajlar ve menü yapılandırmaları yüklenir.
   - `DatabaseManager` ile SQLite/MySQL bağlantısı kurulur, tablolar oluşturulur ve `CacheManager` başlatılır.
   - `RedisManager` (etkinse) Pub/Sub aboneliğini başlatır.
   - `V1LegacyMigrator.migrateClaims()` ile eski V1 arazileri SQL'e aktarılır.
   - `CombatManager`, `ClaimManager`, `VisualizationManager` ve `WarpManager` başlatılır; warplar yüklendikten sonra `ClaimManager.initialize()` ile profiller ve uzamsal indeks (`ChunkPosition -> ClaimProfile`) kurulur.
   - `MinimapManager`, `CommandHandler`, `ListenerManager`, `HookManager`, `ClaimDecayManager`, `LandClaimAPIImpl` ve `UpdateManager` devreye alınır.
3. **`onDisable()`:** Komut havuzu kapatılır, warplar senkron kaydedilir, aktif `BlockDisplay` görselleştirmeleri temizlenir, Veritabanı ve Redis bağlantıları kapatılır.

---

## 4. Çekirdek Sistemler ve İş Mantığı

### 4.1. Veri Modelleri (`models/`)
- **[`ClaimProfile.java`](file:///c:/Users/onurc/Desktop/LandClaim/src/main/java/org/ayosynk/landClaimPlugin/models/ClaimProfile.java):** Arazinin tüm durumunu tutar: `profileId`, `realOwnerId`, `name`, `ownerAlias`, `ownedChunks` (`Set<ChunkPosition>`), `visitorFlags`, `trustedPlayerFlags`, `roles` (varsayılan `Member` ve `CoOwner` rolleri), `memberRoles`, `allyFlags`, `bannedPlayers`, `warps`, `claimColor` (Hex), `visualizationMode` (`DISPLAY_ENTITY` / `PARTICLE`), giriş/çıkış başlık ayarları (`enterTitle`, `leaveTitle`), PvP durumu (`pvpEnabled`, `pvpTimerEnd`) ve satın alınmış bonus slotlar (`bonusRoleSlots`, `bonusMemberSlots`, `bonusWarpSlots`).
- **[`ClaimPlayer.java`](file:///c:/Users/onurc/Desktop/LandClaim/src/main/java/org/ayosynk/landClaimPlugin/models/ClaimPlayer.java):** Oyuncu bazlı verileri tutar: `autoClaim`, `autoUnclaim`, `visualizationMode`, `bonusClaimBlocks`, `activeProfileId` (Çoklu Profil sistemi için) ve `decayExempt`.
- **[`ChunkPosition.java`](file:///c:/Users/onurc/Desktop/LandClaim/src/main/java/org/ayosynk/landClaimPlugin/models/ChunkPosition.java):** Değişmez (immutable) Java `record` yapısıdır (`world`, `x`, `z`). Komşu ve çapraz bitişiklik kontrolleri (`getNeighbors`, `isAdjacentTo`) burada yer alır.
- **[`Role.java`](file:///c:/Users/onurc/Desktop/LandClaim/src/main/java/org/ayosynk/landClaimPlugin/models/Role.java):** Profil içi rol tanımı (`id`, `ownerId`, `name`, `priority`, `flags`).
- **[`Warp.java`](file:///c:/Users/onurc/Desktop/LandClaim/src/main/java/org/ayosynk/landClaimPlugin/models/Warp.java):** İsim, `Location`, `Material icon` ve `isPublic` (sunucu geneli herkese açık warp listesi desteği) alanlarını içerir.
- **[`BlockPermission.java`](file:///c:/Users/onurc/Desktop/LandClaim/src/main/java/org/ayosynk/landClaimPlugin/models/BlockPermission.java):** Blok türlerini izin bayraklarına eşler (`CONTAINERS`, `DOORS`, `TRAPDOORS`, `FENCE_GATES`, `REDSTONE`, `BEDS`, `WORKSTATIONS`, `LECTERNS`, `BELLS`).

### 4.2. İzin Çözümleme Zinciri (`PermissionResolver`)
[`PermissionResolver.java`](file:///c:/Users/onurc/Desktop/LandClaim/src/main/java/org/ayosynk/landClaimPlugin/managers/PermissionResolver.java) katmanlı ve birleştirme yapmayan (ilk eşleşen katman karar verir) bir yetki kontrolü uygular:
1. **Yasaklı Kontrolü (Ban):** `profile.isBanned(playerId)` ise her bayrak **kesinlikle reddedilir** (admin veya rol üyeliği dahi geçersiz kılamaz).
2. **Sahip (Owner):** `profile.isOwner(playerId)` ise her bayrak **izinli**.
3. **Rol (Role):** Oyuncunun profildeki rolü (`Member`, `CoOwner` veya özel rol) ilgili bayrağa sahipse **izinli**.
4. **Güvenilen (Trusted):** Oyuncuya özel atanmış bayraklarda (`trustedPlayerFlags`) varsa **izinli**.
5. **Müttefik (Ally):** Oyuncu müttefik bir klanın/profilin sahibi veya üyesiyse ve hedef profilde o müttefiğe bu bayrak verilmişse **izinli**.
6. **Ziyaretçi (Visitor):** `config.yml` içinde `visitorSettings.locked: true` ise sunucu varsayılanları (`defaultFlags`), değilse profilin kendi `visitorFlags` ayarları uygulanır.

### 4.3. Koruma Dinleyicileri (`listeners/protections/`)
8 özelleşmiş dinleyici sunucudaki tüm etkileşimleri korur:
- `BlockProtectionListener`: Blok kırma, koyma, yakma (`BLOCK_BREAK`, `BLOCK_PLACE`, `BLOCK_IGNITE`), kova, gübreleme, ekin çiğneme.
- `InteractProtectionListener`: Kapı, tuzak kapısı, çit kapısı, sandık/konteyner, çalışma masası, yatak, redstone, kürsü, çan, tabela düzenleme, Ender Pearl / Chorus Fruit.
- `EntityProtectionListener`: Hayvan/canavar hasarı, çiftleştirme, kırpma, köylü ticareti, besleme, tasma, zırh askısı ve eşya çerçevesi koruma.
- `ExplosionProtectionListener`: TNT, Creeper ve diğer patlamaların claimed chunk'lara zarar vermesini engeller.
- `PistonProtectionListener`: Pistonların arazi sınırları dışından içine veya içinden dışına blok itmesini/çekmesini engeller.
- `PvpProtectionListener`: Arazi içi PvP koruması. `pvp.forceEnabled` veya arazi bazlı `/claim pvp` ayarını kontrol eder; `pvp.combatTagBypass: true` ise savaş etiketli oyuncuların güvenli bölgeye kaçarak korunmasını engeller.
- `VehicleProtectionListener`: Araç yerleştirme, binme ve kırma koruması.
- `ItemProtectionListener`: Eşya toplama ve yere atma koruması (`PICKUP_ITEMS`, `DROP_ITEMS`).
- **Ek Dinleyiciler:** `CommandBlocker` (başkasının arazisinde `blockCmd` listesindeki komutları engeller), `EventListener` (araç/hareket/chunk giriş-çıkış başlıkları, banlı oyuncuları sınırdan geri itme, auto-claim/auto-unclaim), `MinimapListener`, `PlayerJoinListener`.

### 4.4. Vahşi Doğa Koruması (`WildernessProtection`)
[`WildernessProtection.java`](file:///c:/Users/onurc/Desktop/LandClaim/src/main/java/org/ayosynk/landClaimPlugin/managers/WildernessProtection.java), `wildernessProtection.enabled: true` yapıldığında sahipsiz (unclaimed) chunk'larda yapı/etkileşim bayraklarını (`BLOCK_BREAK`, `BLOCK_PLACE` vb.) yasaklar. Sadece kasaba/klan sunucuları için tasarlanmıştır; `exceptionWorlds` ve `landclaim.admin` istisnalarını destekler.

### 4.5. Görselleştirme, Elde Tutulan Minimap ve Pasif Arazi Silinmesi
- **`VisualizationManager`:** Oyunculara arazi sınırlarını iki modda gösterir:
  - `DISPLAY_ENTITY`: Claim rengine göre boyanmış cam (`BlockDisplay`) varlıkları kullanır.
  - `PARTICLE`: Parçacık efektleri kullanır (Bedrock/Geyser oyuncuları otomatik olarak `PARTICLE` moduna geçirilir).
  - Kenar birleştirme önbelleği (`mergedEdgesCache`, maks. 100 girdi) ile bitişik chunk'ların iç sınırlarını gizleyerek sadece dış çerçeveyi çizer.
- **`MinimapManager` & `TerritoryMapRenderer`:** Oyunculara `/claim map` ile verilen özel bir `FILLED_MAP` eşyası üzerinde 128×128 piksellik canlı radar haritası çizer. Claim renklerini, chunk sınırlarını ve oyuncunun yönünü gerçek zamanlı gösterir; sağ tıkla yakınlaştırma seviyesi değiştirilebilir.
- **`ClaimDecayManager`:** `decay.enabled: true` olduğunda yapılandırılan saat aralığında (`checkIntervalHours`) çevrimdışı süresi `inactiveDays` (varsayılan 14 gün) sınırını aşan oyuncuların arazilerini otomatik temizler ve `ClaimDeleteEvent.DeleteReason.INACTIVITY_DECAY` fırlatır. `onlyCheckOwner: false` ise aktif üyeler araziyi silinmekten korur.

### 4.6. Folia ve Geyser/Bedrock Desteği
- **[`FoliaScheduler.java`](file:///c:/Users/onurc/Desktop/LandClaim/src/main/java/org/ayosynk/landClaimPlugin/util/FoliaScheduler.java):** Reflection ile Folia'yı algılar; `GlobalRegionScheduler`, `AsyncScheduler`, `RegionScheduler` ve `EntityScheduler` çağrılarını soyutlayarak eklentinin hem Paper hem Folia'da sorunsuz çalışmasını sağlar.
- **`GeyserHelper` & `GeyserFormHelper`:** Geyser 2.x kuruluysa Bedrock oyuncularına Anvil/sohbet girdisi yerine yerel Bedrock `CustomForm` ve onaylar için `ModalForm` sunar.

---

## 5. Veritabanı ve Önbellek Mimarisi (`db/` & `managers/`)

[`DatabaseManager.java`](file:///c:/Users/onurc/Desktop/LandClaim/src/main/java/org/ayosynk/landClaimPlugin/db/DatabaseManager.java) **HikariCP** üzerinden **SQLite**, **MySQL** ve **MariaDB** destekler. Tüm veritabanı işlemleri `CompletableFuture` ile asenkron yürütülür. Tablo ön eki varsayılan olarak `lc_`'dir:

| Tablo Adı (`lc_*`) | Sorumlu DAO | İçerik |
| :--- | :--- | :--- |
| `lc_players` | `SQLPlayerDao` | Oyuncu UUID, `auto_claim`, `auto_unclaim`, `visualization_mode`, `bonus_blocks`, `active_profile_id`, `decay_exempt` |
| `lc_claim_profiles` | `SQLProfileDao` | Profil ID (`owner_id`), `real_owner_id`, `name`, `claim_color`, `vis_mode`, başlık ayarları, `owner_alias`, PvP ayarları, bonus slotlar |
| `lc_claimed_chunks` | `SQLProfileDao` | `chunk_id` (`world:x:z` veya benzeri anahtar) -> `owner_id` (profil ID) eşlemesi |
| `lc_profile_roles` | `SQLProfileDao` | Özel ve varsayılan roller (`id`, `owner_id`, `name`, `priority`, `flags`) |
| `lc_profile_trusted_players` | `SQLProfileDao` | Güvenilen oyuncular ve bayrak listeleri |
| `lc_profile_visitor_flags` | `SQLProfileDao` | Profil bazlı ziyaretçi izin bayrakları |
| `lc_profile_member_roles` | `SQLProfileDao` | Üye -> Rol eşlemeleri |
| `lc_profile_ally_flags` | `SQLProfileDao` | Müttefik profiller ve paylaşılan bayraklar |
| `lc_profile_banned_players` | `SQLProfileDao` | Yasaklı oyuncular ve `banned_at` zaman damgası |
| `lc_warps` | `SQLWarpDao` | `owner_id`, `name`, dünya, koordinatlar (`x, y, z, yaw, pitch`), `icon`, `is_public` |

- **Önbellek (`CacheManager`):** `profileCache` (maks. 10.000) ve `playerCache` (maks. 5.000) Caffeine önbellekleri istatistik kaydıyla (`recordStats()`) tutulur. Ayrıca `ClaimManager` içinde $O(1)$ chunk sorgulaması için `ConcurrentHashMap<ChunkPosition, ClaimProfile>` uzamsal indeksi bulunur.
- **Redis Senkronizasyonu (`RedisManager`):** Etkinleştirildiğinde `landclaim:sync` kanalı üzerinden `INVALIDATE_PLAYER:<uuid>` ve `INVALIDATE_PROFILE:<uuid>` mesajları yayınlayarak çoklu sunucu ağlarında önbellek tutarlılığını sağlar (5 başarısız denemeye kadar otomatik yeniden bağlanma).

---

## 6. Yapılandırma (`PluginConfig.java`)

Okaeri Configs ile yönetilen `config.yml` başlıca şu bölümleri içerir:
- **Genel:** `prefix` (MiniMessage), `language` (`en-US`), `requireConnectedClaims`, `allowDiagonalConnections`, `blockWorld`, `blockCmd`, `cooldownUnstuck` (30s).
- **Çoklu Profil:** `multiProfilesEnabled` (varsayılan `false`), `maxProfilesPerPlayer` (varsayılan `2`).
- **Limitler:** `chunkClaimLimit` (5), `maxBonusClaimBlocks` (0 = sınırsız), `maxTotalClaimLimit` (0 = sınırsız), `maxMemberships` (1), `maxClaimMembers` (5), `maxWarps` (3).
- **Boşluk Kuralları:** `worldguardGap` (0), `minClaimGap` (0).
- **Bildirim & Görünüm:** `actionbarEnabled` (true), `actionbarUpdateInterval` (20 tick), `claimChatNotifications` (false), `geyserForms` (true), `minimap.*`.
- **PvP & Savaş:** `pvp.forceEnabled` (false), `pvp.combatTagBypass` (true).
- **Pasif Arazi Silinmesi (`decay`):** `enabled` (false), `inactiveDays` (14), `checkIntervalHours` (12), `exemptPermission` (`landclaim.decay.exempt`), `onlyCheckOwner` (true).
- **Güvenlik & Denetim:** `visitorSettings.locked`, `visitorSettings.defaultFlags`, `wildernessProtection.*`, `useSeparatePremission` (false), `bannedClaimNamesFile` (`banned-claim-name.txt`).
- **Altyapı:** `database.*` (SQLite/MySQL/MariaDB, `LANDCLAIM_DB_PASSWORD` ortam değişkeni desteği), `redis.*`, `updateChecker.*` (Modrinth proje ID `PAlDTriF`), `dynmap/bluemap/squaremap/pl3xmap`.

---

## 7. Komutlar, İzinler ve GUI Menüler

### 7.1. Komut Sistemi (`CommandHandler`)
Tüm komutlar `/claim` (kısayollar: `/c`, `/landclaim`) altında **Incendo Cloud** ile yönetilir. Paper'da 4 iş parçacıklı özel bir `LandClaim-Command-Worker` havuzunda, Folia'da ise doğrudan çağıran bölge iş parçacığında çalışır. Savaş halindeki oyuncular `CombatBlockedException` ile engellenir.

- **Temel & Arazi İşlemleri:** `/claim`, `/claim radius <1-5>`, `/claim auto`, `/claim profiles`, `/claim create <name>`, `/claim rename <name>`, `/claim color <color>`, `/claim pvp <on/off> [time]`, `/claim unstuck`, `/claim abandon`, `/claim info`, `/claim map` (`/claim minimap`).
- **Görselleştirme & Bildirim:** `/claim visible`, `/claim toggle <mode>` (`/claim visualization <mode>`), `/claim notify` (`/claim chatnotify`).
- **Arazi Bırakma (`UnclaimCommand`):** `/unclaim`, `/unclaim auto`, `/unclaim radius <1-5>`, `/unclaim all`, `/unclaim all confirm`.
- **Menü Kısayolları:** `/claim menu` ve alt kısayollar (`settings`, `members`, `roles`, `trusted`, `visitors`, `allies`, `map`, `warps`).
- **Sosyal & Yönetim:**
  - `MemberCommand`: `member invite/kick/list`, `accept/deny <name>`
  - `TrustCommand`: `trust invite/accept/deny/remove/list`
  - `AllyCommand`: `ally invite/accept/deny/remove <name>`
  - `BanCommand`: Yasaklama/yasak kaldırma (sınırda geri itme ve içerideyse dışarı ışınlama)
  - `Warp`: `setwarp <name> [public|private]`, `delwarp <name>`, `warp <name> | <owner>:<name>`, `publicwarps`, `warps`
  - `BuyCommand` / `SellCommand`: Ekonomi eklentisi entegrasyonlu satın alma/satış komutları.
- **Yönetici Komutları (`AdminCommand` - Konsol & Seçici `@p/@s/@r/@a` destekli):**
  - `admin check`, `admin unclaim`, `admin edit <player>`
  - `admin add/set/remove/reset chunk ...` (esnek argüman sırası destekli)
  - `admin setalias <claim> <alias>`
  - `admin trust list <owner>`, `admin trust who <player>`
  - `admin decay run`, `admin decay exempt <player> [true|false]`, `admin decay list`
  - `admin reload` / `/claim reload`

### 7.2. İzin Düğümleri (`plugin.yml`)
- `landclaim.*` (tüm izinler, varsayılan `false`)
- `landclaim.admin` (OP - tüm korumaları ve limitleri atlar)
- `landclaim.decay.exempt` (OP - pasif arazi silinmesinden muafiyet)
- `landclaim.update.notify` (OP - girişte güncelleme bildirimi)
- Dinamik limit izinleri: `landclaim.limit.<n>`, `landclaim.warps.limit.<n>`, `landclaim.createrole.<n>`
- Oyuncu izinleri (varsayılan `true`): `landclaim.claim`, `landclaim.unclaim`, `landclaim.auto`, `landclaim.minimap`, `landclaim.notify`, `landclaim.ban`, `landclaim.list`, `landclaim.unstuck`, `landclaim.member`, `landclaim.trust`, `landclaim.ally`, `landclaim.abandon`, `landclaim.create`, `landclaim.visible`, `landclaim.toggle`, `landclaim.info`, `landclaim.setwarp`, `landclaim.delwarp`, `landclaim.warp`, `landclaim.pvp`, `landclaim.rename`, `landclaim.color`, `landclaim.unclaimall`, `landclaim.leave`, `landclaim.menu.*`.

### 7.3. GUI Sistemi (`gui/` & `config/menus/`)
Özel `CustomGui` / `PaginatedGui` çatısı üzerine kurulu 27 adet etkileşimli envanter menüsü ve bunlara karşılık gelen 23 adet Okaeri menü yapılandırma sınıfı bulunur:
- `MainMenuGUI`, `ProfileSelectorGUI`, `ClaimSettingsGUI`, `ChangeClaimColorGUI`, `RenameClaimGUI`, `TitleToggleGUI`
- `MemberManagementGUI`, `PlayerControlPanelGUI`, `RoleManagementGUI`, `RoleEditGUI`, `RoleSetupGUI`, `RoleSelectionGUI`
- `TrustManagementGUI`, `PlayerTrustPermissionGUI`, `OnlinePlayerSelectorGUI`
- `AllyManagementGUI`, `AllyControlPanelGUI`, `AllyPremissionsGUI`, `VisitorSettingsGUI`
- `WarpManagementGUI`, `WarpControlPanelGUI`, `WarpChangeIconGUI`, `PublicWarpsGUI`, `WarpDisambiguationGUI` (aynı isimli herkese açık warplar için ayrıştırma menüsü)
- `AnvilInputGUI`, `ConfirmationGUI`

---

## 8. Entegrasyonlar ve Geliştirici API'si

### 8.1. Üçüncü Parti Eklentiler
- **Web Haritaları:** `BlueMapHook`, `DynmapHook`, `SquaremapHook`, `Pl3xMapHook` (her biri için `config.yml` üzerinden dolgu/kenarlık rengi ve saydamlık ayarı).
- **WorldGuard:** `WorldGuardHook`, `allow-land-claims` durum bayrağı ile belirli bölgelerde (ör. Warzone/Wilderness) boşluk kuralını aşarak arazi alımına izin verir; 3 boyutlu hacimsel kesişim ve `worldguardGap` kontrolü yapar.
- **Savaş Eklentileri:** `DeluxeCombatHook`, `PvPManagerHook`, `EternalCombatHook` ve `CombatLogX` desteği.
- **PlaceholderAPI:** İki ayrı genişletme kayıtlıdır:
  - `LandClaimExpansion` (`%landclaim_*%`): `owner`, `owner_uuid`, `name`, `is_claimed`, `members`, `size`, `pvp`, `role`, `world`, `x`, `z`, `profile`, `chunks` / `chunks_used`, `limit` / `chunks_max`, `message:<key>`.
  - `ClaimPluginExpansion` (`%claimplugin_*%`): `claims_current`, `claims_max`, `cost_next_claim` (LandClaimPlugin-Economy entegreli) vb.

### 8.2. Genel Geliştirici API'si (`api/`)
Dış eklentiler `LandClaimAPI.getInstance()` üzerinden aşağıdaki yeteneklere erişebilir:
- **Sorgular:** `isChunkClaimed(...)`, `isLocationClaimed(...)`, `getClaimAt(...)`, `getClaimsByOwner(UUID)`, `getClaimsByMember(UUID)`, `getAllClaimProfiles()`, `getClaimById(UUID)`, `getClaimByName(String)`, `getTotalChunksByOwner(UUID)`.
- **Yönetim & Yetki:** `hasPermission(...)`, `transferClaim(...)`, `unclaimAll(...)`, `addBonusBlocks(UUID, int)`, `getBonusBlocks(UUID)`, `setBonusBlocks(UUID, int)`, `isInCombat(Player)`.
- **Özel Bukkit Event'leri (`api/event/`):**
  - `ClaimEvent` (temel sınıf)
  - `ClaimCreateEvent`, `ClaimDeleteEvent` (nedenler arasında `INACTIVITY_DECAY` dahil), `ClaimTransferEvent`
  - `ClaimMemberAddEvent`, `ClaimTrustAddEvent`
  - `PlayerEnterClaimEvent`, `PlayerLeaveClaimEvent`
  - `WarpCreateEvent`, `WarpDeleteEvent`, `WarpPrivacyChangeEvent`

---

## 9. Dış Ağ İstekleri ve Şeffaflık

Eklenti yalnızca aşağıdaki dış uç noktalarla iletişim kurar:
1. **Modrinth API (`https://api.modrinth.com`):** Başlangıçta sürüm kontrolü yapar (`updateChecker.enabled: false` ile kapatılabilir).
2. **bStats (`https://bstats.org`):** Anonim sunucu/oyuncu istatistikleri gönderir (`plugins/bStats/config.yml` üzerinden kapatılabilir).
3. **Kullanıcı Tanımlı Redis / MySQL:** Yalnızca `config.yml` içinde etkinleştirildiğinde bağlanır.
