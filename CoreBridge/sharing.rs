// Additional inbounds on the VPN's live EngineHandler. Only the local dispatcher
// touches the running task. A reply is sent after bind/TUN registration.
use super::*;
use std::io;
use tokio::task::{JoinHandle, JoinSet};

pub(super) struct Request {
    fd: i32,
    address: String,
    port: i32,
    password: String,
    reply: std::sync::mpsc::Sender<io::Result<()>>,
}

pub(super) async fn dispatch(
    mut requests: tokio::sync::mpsc::UnboundedReceiver<Request>,
    engine: Rc<EngineHandler>,
    network: watch::Receiver<u64>,
) {
    let mut active: Option<JoinHandle<()>> = None;
    while let Some(req) = requests.recv().await {
        if let Some(task) = active.take() {
            task.abort();
            let _ = task.await;
        }
        let Request {
            fd,
            address,
            port,
            password,
            reply,
        } = req;
        if fd == -2 {
            let _ = reply.send(Ok(()));
        } else if fd >= 0 {
            let cfg = rv_tun::Config {
                fd,
                mtu: 1500,
                stack: rv_tun::Stack::User,
                network: network.clone(),
                v4: Some((Ipv4Addr::new(198, 18, 10, 1), Ipv4Addr::new(198, 18, 10, 2))),
                v6: Some((
                    "fdfe:dcba:9876::1".parse().unwrap(),
                    "fdfe:dcba:9876::2".parse().unwrap(),
                )),
            };
            let handler = engine.clone();
            active = Some(tokio::task::spawn_local(async move {
                let (_stop, stopped) = oneshot::channel();
                let _ = rv_tun::run(cfg, handler, stopped, |result| {
                    let _ = reply.send(result);
                })
                .await;
            }));
        } else {
            let address = address.parse::<Ipv4Addr>();
            let port = u16::try_from(port);
            let listener = match (address, port) {
                (Ok(ip), Ok(port)) if ip.is_private() && port != 0 && !password.is_empty() => {
                    tokio::net::TcpListener::bind((ip, port)).await
                }
                _ => Err(io::Error::other("invalid hotspot address or credentials")),
            };
            match listener {
                Err(e) => {
                    let _ = reply.send(Err(e));
                }
                Ok(listener) => {
                    let engine = engine.clone();
                    let pass = Rc::new(password);
                    active = Some(tokio::task::spawn_local(async move {
                        let mut clients = JoinSet::new();
                        loop {
                            tokio::select! {
                                accepted = listener.accept() => {
                                    let Ok((socket, peer)) = accepted else {
                                        tokio::time::sleep(std::time::Duration::from_millis(100)).await;
                                        continue;
                                    };
                                    let engine = engine.current();
                                    let pass = pass.clone();
                                    clients.spawn_local(async move {
                                        let _ = proxy::handle_authenticated(&engine, socket, peer, Some(&pass)).await;
                                    });
                                }
                                Some(_) = clients.join_next(), if !clients.is_empty() => {}
                            }
                        }
                    }));
                    let _ = reply.send(Ok(()));
                }
            }
        }
    }
    if let Some(task) = active {
        task.abort();
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_dev_yzewe_rynet_core_Native_sharing<'l>(
    mut env: JNIEnv<'l>,
    _cls: JClass<'l>,
    handle: jlong,
    fd: jint,
    address: JString<'l>,
    port: jint,
    password: JString<'l>,
) {
    let Some(core) = (unsafe { (handle as *const Core).as_ref() }) else {
        throw(&mut env, "VPN disconnected");
        return;
    };
    let (reply, result) = std::sync::mpsc::channel();
    let request = Request {
        fd,
        address: jstr(&mut env, &address),
        port,
        password: jstr(&mut env, &password),
        reply,
    };
    if core.sharing.send(request).is_err() {
        throw(&mut env, "VPN disconnected");
        return;
    }
    match result.recv() {
        Ok(Ok(())) => {}
        Ok(Err(e)) => throw(&mut env, &e.to_string()),
        Err(_) => throw(&mut env, "VPN disconnected"),
    }
}
