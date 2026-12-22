use tower::ServiceBuilder;
use vercel_runtime::axum::VercelLayer;
use vercel_runtime::Error;

#[tokio::main]
async fn main() -> Result<(), Error> {
    let router = daybook_server::app(daybook_server::Config::from_env()?)?;
    let service = ServiceBuilder::new().layer(VercelLayer::new()).service(router);
    vercel_runtime::run(service).await
}
