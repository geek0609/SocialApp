use super::{err, on_rt, Account, CoreResult, SpaceAddress, Uuid};
use rsocialbox::objects::{
    ChatCall, P2pCallOutcome, P2pCallSettings, P2pCapacity, P2pMediaType, P2pPayload, P2pPolicy,
    P2pSignalType,
};

#[derive(uniffi::Record)]
pub struct IceServerItem {
    pub urls: Vec<String>,
    pub username: String,
    pub credential: String,
    pub expires: i64,
}

#[derive(uniffi::Record)]
pub struct CallParticipantItem {
    pub address: String,
    pub muted: bool,
}

#[derive(uniffi::Record)]
pub struct ActiveCallInfo {
    pub scope: String,
    pub call_id: String,
    pub started: i64,
    pub participants: Vec<CallParticipantItem>,
}

fn parse_media(media: &[String]) -> Vec<P2pMediaType> {
    let mut out = Vec::new();
    for m in media {
        match m.trim().to_ascii_lowercase().as_str() {
            "audio" => out.push(P2pMediaType::Audio),
            "video" => out.push(P2pMediaType::Video),
            "screen" => out.push(P2pMediaType::Screen),
            "data" => out.push(P2pMediaType::Data),
            _ => {}
        }
    }
    if out.is_empty() {
        out.push(P2pMediaType::Audio);
    }
    out
}

fn parse_signal_type(kind: &str) -> CoreResult<P2pSignalType> {
    match kind.trim().to_ascii_lowercase().as_str() {
        "accept" => Ok(P2pSignalType::Accept),
        "decline" => Ok(P2pSignalType::Decline),
        "busy" => Ok(P2pSignalType::Busy),
        "cancel" => Ok(P2pSignalType::Cancel),
        "leave" => Ok(P2pSignalType::Leave),
        "hangup" => Ok(P2pSignalType::Hangup),
        "offer" => Ok(P2pSignalType::Offer),
        "answer" => Ok(P2pSignalType::Answer),
        "candidate" => Ok(P2pSignalType::Candidate),
        "heartbeat" => Ok(P2pSignalType::Heartbeat),
        "media" => Ok(P2pSignalType::Media),
        "renegotiate" => Ok(P2pSignalType::Renegotiate),
        _ => Err(err("Unknown call signal type")),
    }
}

fn is_terminal_signal(kind: P2pSignalType) -> bool {
    matches!(
        kind,
        P2pSignalType::Cancel
            | P2pSignalType::Decline
            | P2pSignalType::Busy
            | P2pSignalType::Leave
            | P2pSignalType::Hangup
    )
}

#[uniffi::export]
impl Account {
    pub async fn p2p_ice_servers(&self) -> CoreResult<Vec<IceServerItem>> {
        let client = self.inner.client.clone();
        on_rt(async move {
            Ok(client
                .p2p()
                .ice_servers()
                .await?
                .into_iter()
                .map(|s| IceServerItem {
                    urls: s.urls,
                    username: s.username.unwrap_or_default(),
                    credential: s.credential.unwrap_or_default(),
                    expires: s.expires,
                })
                .collect())
        })
        .await
    }

    pub async fn p2p_ring(&self, chat_id: String, media: Vec<String>) -> CoreResult<String> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let uuid = Uuid::parse_str(chat_id.trim())?;
            let call_uuid = client.p2p().ring(&uuid, parse_media(&media)).await?;
            Ok(call_uuid.to_string())
        })
        .await
    }

    pub async fn p2p_accept(
        &self,
        chat_id: String,
        call_id: String,
        media: Vec<String>,
    ) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            client
                .p2p()
                .accept(
                    &Uuid::parse_str(chat_id.trim())?,
                    Uuid::parse_str(call_id.trim())?,
                    parse_media(&media),
                )
                .await?;
            Ok(())
        })
        .await
    }

    pub async fn p2p_signal_direct(
        &self,
        chat_id: String,
        call_id: String,
        kind: String,
        sdp_or_candidate: String,
    ) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let sig_kind = parse_signal_type(&kind)?;
            let mut payload = P2pPayload::default();
            if !sdp_or_candidate.trim().is_empty() {
                match sig_kind {
                    P2pSignalType::Offer | P2pSignalType::Answer | P2pSignalType::Renegotiate => {
                        payload.sdp = Some(sdp_or_candidate);
                    }
                    P2pSignalType::Candidate => {
                        payload.candidates = vec![sdp_or_candidate];
                    }
                    _ => {}
                }
            }
            let call_uuid = Uuid::parse_str(call_id.trim())?;
            client
                .p2p()
                .signal_direct(
                    &Uuid::parse_str(chat_id.trim())?,
                    call_uuid,
                    sig_kind,
                    payload,
                )
                .await?;
            if is_terminal_signal(sig_kind) {
                client.p2p().end_call(&call_uuid);
            }
            Ok(())
        })
        .await
    }

    pub async fn p2p_join_group_call(
        &self,
        space_address: String,
        call_id: String,
        media: Vec<String>,
    ) -> CoreResult<String> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let space = SpaceAddress::parse(space_address.trim())?;
            let starting = call_id.trim().is_empty();
            let call_uuid = if starting {
                rsocialbox::crypto::uuid_v7()
            } else {
                Uuid::parse_str(call_id.trim())?
            };
            let capacity = Some(P2pCapacity {
                send: true,
                direct_slots: 8,
                forward_slots: 0,
            });
            let settings = starting.then_some(P2pCallSettings {
                title: None,
                video: Some(P2pPolicy::Everyone),
                screen: Some(P2pPolicy::Everyone),
                speak: Some(P2pPolicy::Everyone),
            });
            client
                .p2p()
                .join(&space, call_uuid, parse_media(&media), capacity, settings)
                .await?;
            Ok(call_uuid.to_string())
        })
        .await
    }

    pub async fn p2p_signal_group(
        &self,
        space_address: String,
        call_id: String,
        kind: String,
    ) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let space = SpaceAddress::parse(space_address.trim())?;
            let sig_kind = parse_signal_type(&kind)?;
            let call_uuid = Uuid::parse_str(call_id.trim())?;
            client
                .p2p()
                .signal_group(&space, call_uuid, sig_kind, P2pPayload::default())
                .await?;
            if is_terminal_signal(sig_kind) {
                client.p2p().end_call(&call_uuid);
            }
            Ok(())
        })
        .await
    }

    pub async fn p2p_get_call(
        &self,
        space_address: String,
        call_id: String,
    ) -> CoreResult<Option<ActiveCallInfo>> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let space = SpaceAddress::parse(space_address.trim())?;
            let Some(view) = client.p2p().get_call(&space).await? else {
                return Ok(None);
            };
            if !call_id.trim().is_empty() && view.call_uuid.to_string() != call_id.trim() {
                return Ok(None);
            }
            let participants = view
                .participants
                .into_iter()
                .map(|p| CallParticipantItem {
                    muted: view.muted.contains(&p.account),
                    address: p.account.to_string(),
                })
                .collect();
            Ok(Some(ActiveCallInfo {
                scope: view.scope,
                call_id: view.call_uuid.to_string(),
                started: view.started,
                participants,
            }))
        })
        .await
    }

    pub async fn p2p_record_call(
        &self,
        chat_id: String,
        call_id: String,
        outcome: String,
        duration_secs: i64,
        media: Vec<String>,
    ) -> CoreResult<()> {
        let client = self.inner.client.clone();
        on_rt(async move {
            let out = match outcome.trim().to_ascii_lowercase().as_str() {
                "answered" => P2pCallOutcome::Answered,
                "missed" => P2pCallOutcome::Missed,
                "declined" => P2pCallOutcome::Declined,
                "cancelled" => P2pCallOutcome::Cancelled,
                "failed" => P2pCallOutcome::Failed,
                _ => P2pCallOutcome::Unknown,
            };
            let call_uuid = Uuid::parse_str(call_id.trim())?;
            client
                .chats()
                .record_direct_call(
                    &Uuid::parse_str(chat_id.trim())?,
                    ChatCall {
                        call_uuid,
                        media: parse_media(&media),
                        outcome: Some(out),
                        duration: duration_secs.max(0).saturating_mul(1000),
                    },
                )
                .await?;
            client.p2p().end_call(&call_uuid);
            Ok(())
        })
        .await
    }

    pub fn p2p_media_capability(&self) -> String {
        "Ringing sends a real call invitation. This build cannot send or receive audio or video."
            .into()
    }
}
