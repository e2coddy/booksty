# Каталог объектов SQL из сохранённых миграций

Автоматически извлечён из CREATE TABLE и CREATE FUNCTION. Не является инвентаризацией production. Полные определения и сигнатуры в самих SQL.

## 01-Booksty-01-tables.sql

Таблицы:
- `public.profiles`
- `public.privacy_settings`
- `public.friendships`
- `public.reading_stats`
- `public.pets`
- `public.pet_collection`
- `public.pet_reactions`
- `public.gifts`
- `public.user_accessories`
- `public.recommendations`
- `public.marathons`
- `public.marathon_members`

## 02-Booksty-02-functions.sql

Функции:
- `public.are_friends`
- `public.in_marathon`
- `public.can_share`
- `public.grant_gift`
- `public.init_booksty_profile`

## 03-Booksty-03-policies.sql

Политики, права и другие изменения существующих объектов.

## 04-Booksty-04-update.sql

Таблицы:
- `public.current_reading`

Функции:
- `public.can_share`
- `public.find_booksty_email`

## 05-Booksty-2.0-upgrade.sql

Таблицы:
- `public.booksty_cloud_backups`
- `public.booksty_books_quota`
- `public.booksty_live_library`
- `public.booksty_live_commands`
- `public.booksty_v2_receipts`
- `public.booksty_v2_previous`
- `public.booksty_v2_preferences`
- `public.booksty_v2_conflicts`

Функции:
- `public.booksty_notification_snapshot`
- `public.booksty_backup_save`
- `public.booksty_backup_list`
- `public.booksty_backup_get`
- `public.booksty_books_take_quota`
- `public.booksty_live_info`
- `public.booksty_live_get`
- `public.booksty_live_publish`
- `public.booksty_live_enqueue`
- `public.booksty_live_finish`
- `public.booksty_live_enqueue_book`
- `public.booksty_web_create_marathon`
- `public.booksty_live_enqueue_action`
- `public.booksty_v2_update_social`
- `public.booksty_v2_info`
- `public.booksty_v2_get`
- `public.booksty_v2_previous_get`
- `public.booksty_v2_write`
- `public.booksty_v2_android_commit`
- `public.booksty_v2_server_read`
- `public.booksty_v2_server_commit`
- `public.booksty_v2_prefs_get`
- `public.booksty_v2_pref_put`
- `public.booksty_v2_seen_merge`
- `public.booksty_v2_server_backup`
- `public.booksty_v2_conflict_save`
- `public.booksty_v2_conflict_get`

## 06-Booksty-2.1-storage.sql

Таблицы:
- `public.booksty_v3_head`
- `public.booksty_v3_books`
- `public.booksty_v3_previous`
- `public.booksty_v3_conflicts`
- `public.booksty_v3_backups`

Функции:
- `public.booksty_v3_current`
- `public.booksty_v3_info`
- `public.booksty_v3_get`
- `public.booksty_v3_previous_get`
- `public.booksty_v3_validate`
- `public.booksty_v3_missing_covers`
- `public.booksty_v3_write`
- `public.booksty_v3_android_commit`
- `public.booksty_v3_server_read`
- `public.booksty_v3_server_commit`
- `public.booksty_v3_conflict_save`
- `public.booksty_v3_conflict_get`
- `public.booksty_v3_backup_save`
- `public.booksty_v3_backup_list`
- `public.booksty_v3_backup_read`
- `public.booksty_v3_backup_get`

## 07-Booksty-2.1.3-rpc.sql

Функции:
- `public.booksty_web_int`
- `public.booksty_web_text`
- `public.booksty_web_hist`
- `public.booksty_web_encode`
- `public.booksty_web_base`
- `public.booksty_web_fraction`
- `public.booksty_web_devices`
- `public.booksty_web_total`
- `public.booksty_web_position`
- `public.booksty_web_adjust`
- `public.booksty_web_completion`
- `public.booksty_web_xp_by_pet`
- `public.booksty_web_apply_pages`
- `public.booksty_web_summary`
- `public.booksty_web_normal_pet`
- `public.booksty_web_unlock`
- `public.booksty_web_trim`
- `public.booksty_web_command`
- `public.booksty_web_receipt`

## 08-Booksty-3.0-child-mode.sql

Функции:
- `public.booksty_v2_pref_put`
- `public.booksty_web_apply_pages`

## 09-Booksty-3.0.1-shelves-FIX.sql

Функции:
- `public.booksty_v2_pref_put`

## 10-Booksty-3.1-shelves-visits-spines.sql

Таблицы:
- `public.booksty_spine_photos`

Функции:
- `public.booksty_friend_shelves`
- `public.booksty_spine_register`
- `public.booksty_spine_remove`
- `public.booksty_spine_can_read`

## 11-Booksty-3.1.3-friend-shelves-media.sql

Функции:
- `public.booksty_friend_shelves_media`
- `public.booksty_friend_cover_can_read`

## 12-Booksty-3.3.1-friend-media-permission.sql

Функции:
- `public.booksty_friend_media_for_copy`

