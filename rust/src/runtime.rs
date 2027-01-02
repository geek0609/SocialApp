use std::future::Future;
use std::sync::{Mutex, MutexGuard, OnceLock, PoisonError};
use std::time::Duration;

/// Files pass through memory whole, and rSocialbox holds at most this much of one.
pub(crate) const MAX_FILE_SIZE: usize = 64 * 1024 * 1024;
/// How many direct chat events are read back from the local history.
pub(crate) const KEPT_DIRECT_EVENTS: usize = 5_000;
/// How many messages of a direct or private chat rSocialbox keeps in memory.
pub(crate) const CACHED_MESSAGES: usize = 10_000;
/// The most messages a server lists at once.
pub(crate) const HISTORY_PAGE: i64 = 500;
/// Room for what wraps the attachments in an exported file.
pub(crate) const EXPORT_MARGIN: usize = 1024 * 1024;
/// How many groups are looked up at once while refreshing.
pub(crate) const GROUPS_AT_ONCE: usize = 8;
/// How long to wait for an account that is being closed to let go of its history.
pub(crate) const LOCK_WAIT: Duration = Duration::from_secs(5);
pub(crate) const HISTORY_RETRY: Duration = Duration::from_secs(30);

#[cfg(target_os = "android")]
mod android_runtime {
    use jni::errors::ThrowRuntimeExAndDefault;
    use jni::jni_mangle;
    use jni::objects::{JClass, JObject};
    use jni::EnvUnowned;
    use std::ffi::c_void;
    use std::sync::Mutex;

    static NDK_CONTEXT_INIT: Mutex<bool> = Mutex::new(false);

    #[jni_mangle("net.nosial.socialapp.platform.AndroidPlatformBridge")]
    pub extern "system" fn init_android_runtime<'caller>(
        mut unowned_env: EnvUnowned<'caller>,
        _class: JClass<'caller>,
        context: JObject<'caller>,
    ) {
        unowned_env
            .with_env(|env| -> Result<(), jni::errors::Error> {
                let mut done = NDK_CONTEXT_INIT.lock().unwrap_or_else(|e| e.into_inner());
                if !*done {
                    let vm = env.get_java_vm()?;
                    let app_context = env.new_global_ref(&context)?;
                    unsafe {
                        ndk_context::initialize_android_context(
                            vm.get_raw().cast::<c_void>(),
                            app_context.into_raw().cast::<c_void>(),
                        );
                    }
                    *done = true;
                }
                rustls_platform_verifier::android::init_with_env(env, context)?;
                Ok(())
            })
            .resolve::<ThrowRuntimeExAndDefault>();
    }
}

pub(crate) fn runtime() -> &'static tokio::runtime::Runtime {
    static RT: OnceLock<tokio::runtime::Runtime> = OnceLock::new();
    RT.get_or_init(|| {
        tokio::runtime::Builder::new_multi_thread()
            .enable_all()
            .thread_stack_size(8 * 1024 * 1024)
            .thread_name("socialapp-rt")
            .build()
            .expect("failed to start socialapp tokio runtime")
    })
}

pub(crate) async fn on_rt<F, T>(fut: F) -> CoreResult<T>
where
    F: Future<Output = CoreResult<T>> + Send + 'static,
    T: Send + 'static,
{
    runtime()
        .spawn(fut)
        .await
        .map_err(|e| err(format!("Worker task failed: {e}")))?
}

#[derive(Debug, thiserror::Error, uniffi::Error)]
pub enum CoreError {
    #[error("{reason}")]
    Failed { reason: String },
}

pub(crate) type CoreResult<T> = Result<T, CoreError>;

pub(crate) fn err(msg: impl Into<String>) -> CoreError {
    CoreError::Failed { reason: msg.into() }
}

impl From<rsocialbox::Error> for CoreError {
    fn from(value: rsocialbox::Error) -> Self {
        err(value.to_string())
    }
}

impl From<std::io::Error> for CoreError {
    fn from(value: std::io::Error) -> Self {
        err(value.to_string())
    }
}

impl From<uuid::Error> for CoreError {
    fn from(value: uuid::Error) -> Self {
        err(value.to_string())
    }
}

pub(crate) fn locked<T>(mutex: &Mutex<T>) -> MutexGuard<'_, T> {
    mutex.lock().unwrap_or_else(PoisonError::into_inner)
}

pub(crate) fn hex(bytes: &[u8]) -> String {
    bytes.iter().map(|b| format!("{b:02x}")).collect()
}

pub(crate) fn count(items: usize) -> u32 {
    u32::try_from(items).unwrap_or(u32::MAX)
}

pub(crate) fn check_size(size: usize) -> CoreResult<()> {
    if size > MAX_FILE_SIZE {
        return Err(err("Files over 64 MB are not supported yet."));
    }
    Ok(())
}

pub(crate) fn device_fingerprint(key: &rsocialbox::crypto::TypedKey) -> String {
    hex(&rsocialbox::crypto::hash(key.to_string().as_bytes()))
}
