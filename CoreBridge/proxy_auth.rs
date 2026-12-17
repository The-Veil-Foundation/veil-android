use std::io;
use tokio::io::{AsyncRead, AsyncReadExt, AsyncWrite, AsyncWriteExt};

pub(super) fn http_authorized<'a>(lines: impl Iterator<Item = &'a str>, password: &str) -> bool {
    use base64::Engine as _;
    let token = base64::engine::general_purpose::STANDARD.encode(format!("veil:{password}"));
    lines
        .filter_map(|line| line.split_once(':'))
        .any(|(key, value)| {
            key.eq_ignore_ascii_case("Proxy-Authorization")
                && value
                    .trim()
                    .split_once(' ')
                    .is_some_and(|(scheme, credential)| {
                        scheme.eq_ignore_ascii_case("basic") && credential == token
                    })
        })
}

pub(super) async fn socks_auth(
    s: &mut (impl AsyncRead + AsyncWrite + Unpin),
    password: Option<&str>,
) -> io::Result<()> {
    let mut hdr = [0u8; 2];
    s.read_exact(&mut hdr).await?;
    let mut methods = vec![0u8; hdr[1] as usize];
    s.read_exact(&mut methods).await?;
    let method = if password.is_some() { 2 } else { 0 };
    if !methods.contains(&method) {
        s.write_all(&[5, 255]).await?;
        return Err(io::Error::other("unsupported authentication method"));
    }
    s.write_all(&[5, method]).await?;
    if let Some(password) = password {
        let version = s.read_u8().await?;
        let mut user = vec![0; s.read_u8().await? as usize];
        s.read_exact(&mut user).await?;
        let mut pass = vec![0; s.read_u8().await? as usize];
        s.read_exact(&mut pass).await?;
        let valid = version == 1 && user.as_slice() == b"veil" && pass == password.as_bytes();
        s.write_all(&[1, u8::from(!valid)]).await?;
        if !valid {
            return Err(io::Error::other("invalid proxy credentials"));
        }
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn hotspot_http_requires_session_credentials() {
        let header = "Proxy-Authorization: Basic dmVpbDphYmM=";
        assert!(http_authorized([header].into_iter(), "abc"));
        assert!(!http_authorized([header].into_iter(), "other"));
        assert!(!http_authorized(
            ["Authorization: Basic dmVpbDphYmM="].into_iter(),
            "abc"
        ));
        assert!(!http_authorized([].into_iter(), "abc"));
    }

    #[tokio::test]
    async fn hotspot_socks_requires_session_credentials() {
        for (request, response, allowed) in [
            (&[5, 1, 0][..], &[5, 255][..], false),
            (
                &[5, 1, 2, 1, 4, b'v', b'e', b'i', b'l', 1, b'x'],
                &[5, 2, 1, 1],
                false,
            ),
            (
                &[5, 1, 2, 1, 4, b'v', b'e', b'i', b'l', 1, b'p'],
                &[5, 2, 1, 0],
                true,
            ),
        ] {
            let (mut client, mut server) = tokio::io::duplex(128);
            client.write_all(request).await.unwrap();
            let result = socks_auth(&mut server, Some("p")).await;
            assert_eq!(result.is_ok(), allowed);
            drop(server);
            let mut answer = Vec::new();
            client.read_to_end(&mut answer).await.unwrap();
            assert_eq!(answer, response);
        }
    }
}
