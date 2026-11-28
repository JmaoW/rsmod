-- A realm for online playtests with friends: like 'dev' (no pre-registration, display names assigned
-- automatically, same spawn points and xp rate) but without dev powers. New accounts get no mod
-- level, and passwords are checked (an account's password is the one typed when it was created).
-- Characters are stored per realm, so everyone starts a fresh character here; accounts and their mod
-- levels are shared with the other realms.
--
-- Switch to it with `realm = 'playtest'` in .data/server.toml.
INSERT INTO realms (
    id,
    name,
    description,
    login_message,
    login_broadcast,
    spawn_coord,
    respawn_coord,
    dev_mode,
    require_registration,
    ignore_passwords,
    auto_assign_display_names,
    player_xp_rate_in_hundreds,
    global_xp_rate_in_hundreds
)
SELECT
    3,
    'playtest',
    'Online playtests: no dev powers, passwords checked',
    login_message,
    login_broadcast,
    spawn_coord,
    respawn_coord,
    0,
    0,
    0,
    1,
    player_xp_rate_in_hundreds,
    global_xp_rate_in_hundreds
FROM realms
WHERE name = 'dev';
