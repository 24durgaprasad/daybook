//! Runs the same router on localhost: DATABASE_URL=... SIGNUP_CODE=... cargo run --example local
#[tokio::main]
async fn main() -> Result<(), Box<dyn std::error::Error + Send + Sync>> {
    let router = daybook_server::app(daybook_server::Config::from_env()?)?;
    let listener = tokio::net::TcpListener::bind("127.0.0.1:8787").await?;
    println!("listening on http://127.0.0.1:8787");
    axum::serve(listener, router).await?;
    Ok(())
}
