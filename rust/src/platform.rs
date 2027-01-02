use crate::runtime::{err, CoreResult};
#[cfg(windows)]
use std::path::Path;

/// The key that seals the session saved in `directory`, from the system keychain. `None` when there is none and
/// `create` is off. Fails when the keychain can't be used. Android keeps this key itself.
#[uniffi::export]
pub fn device_key(directory: String, create: bool) -> CoreResult<Option<String>> {
    #[cfg(target_os = "android")]
    {
        let _ = (directory, create);
        Err(err("The system keychain is not available."))
    }
    #[cfg(not(target_os = "android"))]
    {
        let failed = |e: keyring::Error| err(format!("The system keychain is not available: {e}"));
        let entry =
            keyring::Entry::new("SocialApp", &format!("device-key:{directory}")).map_err(failed)?;
        match entry.get_password() {
            Ok(key) => Ok(Some(key)),
            Err(keyring::Error::NoEntry) if create => {
                let key: String = rsocialbox::crypto::random_bytes(32)
                    .iter()
                    .map(|b| format!("{b:02x}"))
                    .collect();
                entry.set_password(&key).map_err(failed)?;
                Ok(Some(key))
            }
            Err(keyring::Error::NoEntry) => Ok(None),
            Err(e) => Err(failed(e)),
        }
    }
}

/// The system's file dialog, for a file to open or, with a `save_as` name, to save. `None` when it is cancelled.
/// `window` is the handle of the window it belongs to, or 0. Only on Windows, where Java's own dialog is the old one.
#[uniffi::export]
pub fn choose_file(
    title: String,
    save_as: Option<String>,
    window: i64,
) -> CoreResult<Option<String>> {
    #[cfg(not(windows))]
    {
        let _ = (title, save_as, window);
        Err(err("There is no file dialog here."))
    }
    #[cfg(windows)]
    {
        let mut dialog = rfd::FileDialog::new().set_title(title);
        if let Some(owner) = std::num::NonZeroIsize::new(window as isize) {
            dialog = dialog.set_parent(&Owner(owner));
        }
        let path = match save_as {
            Some(name) => {
                if let Some(extension) = Path::new(&name)
                    .extension()
                    .and_then(|e| e.to_str())
                    .filter(|e| !e.is_empty())
                {
                    dialog = dialog.add_filter(format!("{extension} file"), &[extension]);
                }
                dialog
                    .add_filter("All files", &["*"])
                    .set_file_name(name)
                    .save_file()
            }
            None => dialog.pick_file(),
        };
        Ok(path.map(|p| p.to_string_lossy().into_owned()))
    }
}

#[cfg(windows)]
struct Owner(std::num::NonZeroIsize);

#[cfg(windows)]
impl raw_window_handle::HasWindowHandle for Owner {
    fn window_handle(
        &self,
    ) -> Result<raw_window_handle::WindowHandle<'_>, raw_window_handle::HandleError> {
        let handle = raw_window_handle::Win32WindowHandle::new(self.0);
        // SAFETY: the app's window stays open while its dialog blocks it
        Ok(unsafe { raw_window_handle::WindowHandle::borrow_raw(handle.into()) })
    }
}

#[cfg(windows)]
impl raw_window_handle::HasDisplayHandle for Owner {
    fn display_handle(
        &self,
    ) -> Result<raw_window_handle::DisplayHandle<'_>, raw_window_handle::HandleError> {
        Ok(raw_window_handle::DisplayHandle::windows())
    }
}

#[uniffi::export]
pub fn delete_device_key(directory: String) -> CoreResult<()> {
    #[cfg(target_os = "android")]
    {
        let _ = directory;
        Ok(())
    }
    #[cfg(not(target_os = "android"))]
    {
        let failed = |e: keyring::Error| err(format!("The system keychain is not available: {e}"));
        let entry =
            keyring::Entry::new("SocialApp", &format!("device-key:{directory}")).map_err(failed)?;
        match entry.delete_credential() {
            Ok(()) | Err(keyring::Error::NoEntry) => Ok(()),
            Err(e) => Err(failed(e)),
        }
    }
}
