// Shared canonical profile table for auth fixtures that previously omitted profiles.
export const REGISTRATION_PROFILE_SCHEMA='CREATE TABLE IF NOT EXISTS site_profiles(user_id TEXT PRIMARY KEY,bio TEXT,public_info TEXT,socials_json TEXT,updated_at INTEGER);';
