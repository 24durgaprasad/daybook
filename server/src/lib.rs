//! Daybook server: accounts, cloud backup and AI, so the app never holds provider keys.

mod ai;

use std::sync::Arc;

use argon2::password_hash::{rand_core::OsRng, PasswordHash, PasswordHasher, PasswordVerifier, SaltString};
use argon2::Argon2;
use tower_http::{compression::CompressionLayer, decompression::RequestDecompressionLayer};
use axum::body::Bytes;
use axum::extract::{DefaultBodyLimit, FromRequestParts, State};
use axum::http::{header, request::Parts, StatusCode};
use axum::response::{IntoResponse, Response};
use axum::routing::{delete, get, post};
use axum::{Json, Router};
use base64::{engine::general_purpose::URL_SAFE_NO_PAD, Engine};
use rand::RngCore;
use serde::Deserialize;
use serde_json::{json, Value};
use sha2::{Digest, Sha256};
use sqlx::postgres::{PgConnectOptions, PgPoolOptions};
use sqlx::PgPool;
use tokio::sync::OnceCell;

type Boxed = Box<dyn std::error::Error + Send + Sync>;

pub struct Config {
    pub database_url: String,
    /// Needed to create an account, so strangers cannot spend the AI quota.
    pub signup_code: String,
    pub groq_key: Option<String>,
    pub gemini_key: Option<String>,
    pub daily_ai_limit: i32,
}

impl Config {
    pub fn from_env() -> Result<Self, Boxed> {
        let var = |k: &str| std::env::var(k).ok().filter(|v| !v.is_empty());
        Ok(Config {
            database_url: var("DATABASE_URL").ok_or("DATABASE_URL is not set")?,
            signup_code: var("SIGNUP_CODE").ok_or("SIGNUP_CODE is not set")?,
            groq_key: var("GROQ_API_KEY"),
            gemini_key: var("GEMINI_API_KEY"),
            daily_ai_limit: var("DAILY_AI_LIMIT").and_then(|v| v.parse().ok()).unwrap_or(100),
        })
    }
}

struct App {
    pool: PgPool,
    schema: OnceCell<()>,
    ai: ai::Ai,
    signup_code: String,
    daily_ai_limit: i32,
}

type Shared = Arc<App>;

const SCHEMA: &str = "
CREATE TABLE IF NOT EXISTS users(
  id BIGSERIAL PRIMARY KEY, email TEXT UNIQUE NOT NULL, password TEXT NOT NULL,
  failures INT NOT NULL DEFAULT 0, locked_until TIMESTAMPTZ, created TIMESTAMPTZ NOT NULL DEFAULT now());
CREATE TABLE IF NOT EXISTS sessions(
  token BYTEA PRIMARY KEY, user_id BIGINT NOT NULL REFERENCES users ON DELETE CASCADE, expires TIMESTAMPTZ NOT NULL);
CREATE TABLE IF NOT EXISTS backups(
  id BIGSERIAL PRIMARY KEY, user_id BIGINT NOT NULL REFERENCES users ON DELETE CASCADE,
  data TEXT NOT NULL, created TIMESTAMPTZ NOT NULL DEFAULT now());
CREATE TABLE IF NOT EXISTS ai_usage(
  user_id BIGINT NOT NULL REFERENCES users ON DELETE CASCADE, day DATE NOT NULL, used INT NOT NULL,
  PRIMARY KEY(user_id, day));
";

/// An error the app can show as it is.
struct Fail(StatusCode, &'static str);

impl IntoResponse for Fail {
    fn into_response(self) -> Response {
        (self.0, Json(json!({ "error": self.1 }))).into_response()
    }
}

impl From<sqlx::Error> for Fail {
    fn from(e: sqlx::Error) -> Self {
        eprintln!("database error: {e}");
        Fail(StatusCode::INTERNAL_SERVER_ERROR, "Something went wrong. Try again.")
    }
}

type Reply = Result<Json<Value>, Fail>;

impl App {
    async fn db(&self) -> Result<&PgPool, Fail> {
        self.schema
            .get_or_try_init(|| async { sqlx::raw_sql(SCHEMA).execute(&self.pool).await.map(|_| ()) })
            .await?;
        Ok(&self.pool)
    }
}

fn digest(token: &str) -> Vec<u8> {
    Sha256::digest(token.as_bytes()).to_vec()
}

/// The signed-in user, from the bearer token.
struct User {
    id: i64,
    token: Vec<u8>,
}

impl FromRequestParts<Shared> for User {
    type Rejection = Fail;

    async fn from_request_parts(parts: &mut Parts, app: &Shared) -> Result<Self, Fail> {
        let signed_out = || Fail(StatusCode::UNAUTHORIZED, "Please sign in again.");
        let token = parts
            .headers
            .get(header::AUTHORIZATION)
            .and_then(|v| v.to_str().ok())
            .and_then(|v| v.strip_prefix("Bearer "))
            .map(digest)
            .ok_or_else(signed_out)?;
        let row: Option<(i64,)> = sqlx::query_as("SELECT user_id FROM sessions WHERE token=$1 AND expires>now()")
            .bind(&token)
            .fetch_optional(app.db().await?)
            .await?;
        row.map(|(id,)| User { id, token }).ok_or_else(signed_out)
    }
}

#[derive(Deserialize)]
struct Credentials {
    email: String,
    password: String,
    #[serde(default)]
    code: String,
}

async fn session(db: &PgPool, user: i64, email: &str) -> Reply {
    let mut raw = [0u8; 32];
    rand::thread_rng().fill_bytes(&mut raw);
    let token = URL_SAFE_NO_PAD.encode(raw);
    sqlx::query("INSERT INTO sessions(token,user_id,expires) VALUES($1,$2,now()+interval '90 days')")
        .bind(digest(&token))
        .bind(user)
        .execute(db)
        .await?;
    Ok(Json(json!({ "token": token, "email": email })))
}

async fn signup(State(app): State<Shared>, Json(c): Json<Credentials>) -> Reply {
    let email = c.email.trim().to_lowercase();
    if c.code != app.signup_code {
        return Err(Fail(StatusCode::FORBIDDEN, "That invite code is not right."));
    }
    // An email address or a plain username.
    if !(3..=200).contains(&email.len()) || email.contains(char::is_whitespace) {
        return Err(Fail(StatusCode::BAD_REQUEST, "Use an email or a username of at least 3 characters."));
    }
    if !(8..=200).contains(&c.password.len()) {
        return Err(Fail(StatusCode::BAD_REQUEST, "Use a password of at least 8 characters."));
    }
    let salt = SaltString::generate(&mut OsRng);
    let hash = Argon2::default()
        .hash_password(c.password.as_bytes(), &salt)
        .map_err(|_| Fail(StatusCode::INTERNAL_SERVER_ERROR, "Could not create the account."))?
        .to_string();
    let db = app.db().await?;
    let row: Option<(i64,)> =
        sqlx::query_as("INSERT INTO users(email,password) VALUES($1,$2) ON CONFLICT(email) DO NOTHING RETURNING id")
            .bind(&email)
            .bind(hash)
            .fetch_optional(db)
            .await?;
    let (id,) = row.ok_or(Fail(StatusCode::CONFLICT, "That name already has an account."))?;
    session(db, id, &email).await
}

async fn login(State(app): State<Shared>, Json(c): Json<Credentials>) -> Reply {
    let email = c.email.trim().to_lowercase();
    let wrong = || Fail(StatusCode::UNAUTHORIZED, "Wrong username or password.");
    let db = app.db().await?;
    let row: Option<(i64, String, bool)> =
        sqlx::query_as("SELECT id,password,COALESCE(locked_until>now(),false) FROM users WHERE email=$1")
            .bind(&email)
            .fetch_optional(db)
            .await?;
    let (id, stored, locked) = row.ok_or_else(wrong)?;
    if locked {
        return Err(Fail(StatusCode::TOO_MANY_REQUESTS, "Too many tries. Wait 15 minutes."));
    }
    let ok = PasswordHash::new(&stored)
        .is_ok_and(|h| Argon2::default().verify_password(c.password.as_bytes(), &h).is_ok());
    if !ok {
        // The tenth wrong password in a row locks the account for a while.
        sqlx::query(
            "UPDATE users SET failures=CASE WHEN failures>=9 THEN 0 ELSE failures+1 END,
             locked_until=CASE WHEN failures>=9 THEN now()+interval '15 minutes' ELSE locked_until END WHERE id=$1",
        )
        .bind(id)
        .execute(db)
        .await?;
        return Err(wrong());
    }
    sqlx::query("UPDATE users SET failures=0, locked_until=NULL WHERE id=$1").bind(id).execute(db).await?;
    session(db, id, &email).await
}

async fn logout(State(app): State<Shared>, user: User) -> Reply {
    sqlx::query("DELETE FROM sessions WHERE token=$1").bind(user.token).execute(app.db().await?).await?;
    Ok(Json(json!({})))
}

async fn delete_account(State(app): State<Shared>, user: User) -> Reply {
    sqlx::query("DELETE FROM users WHERE id=$1").bind(user.id).execute(app.db().await?).await?;
    Ok(Json(json!({})))
}

async fn put_backup(State(app): State<Shared>, user: User, body: String) -> Reply {
    if serde_json::from_str::<Value>(&body).ok().and_then(|v| v.get("entries").map(Value::is_array)) != Some(true) {
        return Err(Fail(StatusCode::BAD_REQUEST, "That is not a Daybook backup."));
    }
    let db = app.db().await?;
    sqlx::query("INSERT INTO backups(user_id,data) VALUES($1,$2)").bind(user.id).bind(body).execute(db).await?;
    // Keep a few older copies so one bad upload is recoverable.
    sqlx::query(
        "DELETE FROM backups WHERE user_id=$1 AND id NOT IN
         (SELECT id FROM backups WHERE user_id=$1 ORDER BY id DESC LIMIT 5)",
    )
    .bind(user.id)
    .execute(db)
    .await?;
    Ok(Json(json!({})))
}

async fn get_backup(State(app): State<Shared>, user: User) -> Result<Response, Fail> {
    let row: Option<(String,)> = sqlx::query_as("SELECT data FROM backups WHERE user_id=$1 ORDER BY id DESC LIMIT 1")
        .bind(user.id)
        .fetch_optional(app.db().await?)
        .await?;
    Ok(match row {
        Some((data,)) => ([(header::CONTENT_TYPE, "application/json")], data).into_response(),
        None => StatusCode::NO_CONTENT.into_response(),
    })
}

/// Counts one AI request against today's limit.
async fn spend(app: &App, user: &User) -> Result<(), Fail> {
    let used: Option<(i32,)> = sqlx::query_as(
        "INSERT INTO ai_usage(user_id,day,used) VALUES($1,CURRENT_DATE,1)
         ON CONFLICT(user_id,day) DO UPDATE SET used=ai_usage.used+1 WHERE ai_usage.used<$2 RETURNING used",
    )
    .bind(user.id)
    .bind(app.daily_ai_limit)
    .fetch_optional(app.db().await?)
    .await?;
    used.map(|_| ()).ok_or(Fail(StatusCode::TOO_MANY_REQUESTS, "Today's AI limit is used up."))
}

#[derive(Deserialize)]
struct FileRequest {
    note: String,
    now: String,
}

async fn file_note(State(app): State<Shared>, user: User, Json(r): Json<FileRequest>) -> Reply {
    if r.note.len() > 2000 || r.now.len() > 40 {
        return Err(Fail(StatusCode::BAD_REQUEST, "That note is too long."));
    }
    spend(&app, &user).await?;
    let reply = app.ai.file(&r.note, &r.now).await.ok_or(Fail(StatusCode::BAD_GATEWAY, "The AI is busy. Will retry."))?;
    Ok(Json(json!({ "reply": reply })))
}

async fn transcribe(State(app): State<Shared>, user: User, audio: Bytes) -> Reply {
    if audio.is_empty() {
        return Err(Fail(StatusCode::BAD_REQUEST, "The recording is empty."));
    }
    spend(&app, &user).await?;
    let text = app.ai.transcribe(audio.to_vec()).await.ok_or(Fail(StatusCode::BAD_GATEWAY, "Voice is busy. Will retry."))?;
    Ok(Json(json!({ "text": text })))
}

pub fn app(config: Config) -> Result<Router, Boxed> {
    // Neon's pooler and prepared statements do not mix well, so none are cached.
    let options: PgConnectOptions = config.database_url.parse::<PgConnectOptions>()?.statement_cache_capacity(0);
    let shared = Arc::new(App {
        pool: PgPoolOptions::new().max_connections(3).connect_lazy_with(options),
        schema: OnceCell::new(),
        ai: ai::Ai {
            http: reqwest::Client::builder().timeout(std::time::Duration::from_secs(60)).build()?,
            groq_key: config.groq_key,
            gemini_key: config.gemini_key,
        },
        signup_code: config.signup_code,
        daily_ai_limit: config.daily_ai_limit,
    });
    Ok(Router::new()
        .route("/health", get(|| async { "ok" }))
        .route("/v1/signup", post(signup))
        .route("/v1/login", post(login))
        .route("/v1/logout", post(logout))
        .route("/v1/account", delete(delete_account))
        .route("/v1/backup", get(get_backup).put(put_backup))
        .route("/v1/ai/file", post(file_note))
        .route("/v1/ai/transcribe", post(transcribe))
        // Vercel limits what is sent to 4.5 MB; backups arrive gzipped, so allow more once unpacked.
        .layer(DefaultBodyLimit::max(32_000_000))
        .layer(RequestDecompressionLayer::new())
        .layer(CompressionLayer::new())
        .with_state(shared))
}
