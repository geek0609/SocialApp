use rsocialbox::client::inbox::{mail_folder, MailDraft};
use rsocialbox::objects::{
    DeliveryStatus, FileReference, LinkCode, LinkRequest, PeerAddress, Shareable, SpaceAddress,
};
use rsocialbox::SocialboxClient;
use std::collections::HashMap;
use std::sync::{Arc, Mutex};
use uuid::Uuid;

mod admin;
mod backups;
mod boards;
mod bots;
mod calls;
mod chats;
mod contacts;
mod conversations;
mod drive;
mod letter;
mod mail;
mod mapping;
mod notifications;
mod platform;
mod profile;
mod recovery;
mod runtime;
mod security;
mod session;
mod spaces;
mod streams;
mod transfers;
mod types;

#[cfg(test)]
mod tests;

pub use admin::*;
pub use backups::*;
pub use bots::*;
pub use calls::*;
pub use contacts::*;
pub use conversations::*;
pub use letter::*;
pub use platform::*;
pub use profile::*;
pub use runtime::*;
pub use session::*;
pub use spaces::*;
pub use types::*;

pub(crate) use mapping::map_message;
pub(crate) use streams::classify_stream;

uniffi::setup_scaffolding!();

#[derive(Clone)]
pub(crate) struct AccountInner {
    pub(crate) client: SocialboxClient,
    pub(crate) file_refs: Arc<Mutex<HashMap<String, FileReference>>>,
    pub(crate) pending_links: Arc<Mutex<HashMap<String, (LinkCode, LinkRequest)>>>,
    pub(crate) active_transfers: Arc<transfers::Transfers>,
    pub(crate) keeper: Arc<streams::Keeper>,
}

#[derive(uniffi::Object)]
pub struct Account {
    pub(crate) inner: AccountInner,
}
