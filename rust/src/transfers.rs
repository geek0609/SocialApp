use super::{err, locked, runtime, CoreResult};
use std::collections::HashMap;
use std::future::Future;
use std::sync::Mutex;
use tokio::task::AbortHandle;
use uuid::Uuid;

#[derive(Default)]
pub(super) struct Transfers(Mutex<HashMap<String, AbortHandle>>);

struct Registration<'a> {
    transfers: &'a Transfers,
    id: String,
}

impl Drop for Registration<'_> {
    fn drop(&mut self) {
        // UniFFI can drop the caller before the Tokio worker finishes.
        if let Some(task) = locked(&self.transfers.0).remove(&self.id) {
            task.abort();
        }
    }
}

impl Transfers {
    pub(super) async fn run<T: Send + 'static>(
        &self,
        id: &str,
        work: impl Future<Output = CoreResult<T>> + Send + 'static,
    ) -> CoreResult<T> {
        let id = match id.trim() {
            "" => Uuid::new_v4().to_string(),
            id => id.to_owned(),
        };
        let task = {
            let mut tasks = locked(&self.0);
            if tasks.contains_key(&id) {
                return Err(err("This transfer is already running."));
            }
            let worker = runtime().spawn(work);
            tasks.insert(id.clone(), worker.abort_handle());
            worker
        };
        let _registration = Registration {
            transfers: self,
            id,
        };
        match task.await {
            Ok(result) => result,
            Err(e) if e.is_cancelled() => Err(err("Transfer cancelled.")),
            Err(e) => Err(err(format!("Transfer failed: {e}"))),
        }
    }

    pub(super) fn cancel(&self, id: &str) -> bool {
        let id = id.trim();
        let tasks = locked(&self.0);
        let mut cancelled = false;
        for (key, task) in tasks.iter() {
            if (id.is_empty() || id == key) && !task.is_finished() {
                task.abort();
                cancelled = true;
            }
        }
        cancelled
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::sync::Arc;
    use tokio::sync::oneshot;

    #[test]
    fn transfers_follow_their_caller_and_reject_duplicate_ids() {
        runtime().block_on(async {
            let transfers = Arc::new(Transfers::default());
            for drop_caller in [false, true] {
                let (started, ready) = oneshot::channel();
                let (mut finished, stop) = oneshot::channel::<()>();
                let tasks = transfers.clone();
                let caller = runtime().spawn(async move {
                    tasks
                        .run("file", async move {
                            started.send(()).unwrap();
                            let _ = stop.await;
                            Ok(())
                        })
                        .await
                });
                ready.await.unwrap();
                assert!(transfers.run(" file ", async { Ok(()) }).await.is_err());
                assert!(!transfers.cancel("other"));
                if drop_caller {
                    caller.abort();
                    assert!(caller.await.unwrap_err().is_cancelled());
                } else {
                    assert!(transfers.cancel("file"));
                    assert!(caller.await.unwrap().is_err());
                }
                tokio::time::timeout(std::time::Duration::from_secs(5), finished.closed())
                    .await
                    .expect("transfer still running");
                assert!(locked(&transfers.0).is_empty());
                transfers.run("file", async { Ok(()) }).await.unwrap();
            }
        });
    }
}
