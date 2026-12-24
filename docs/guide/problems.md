# Common problems

**Guide:** [Signing in](signing-in.md) · [Requesting](requesting.md) · [Approving](approving.md) · Common problems

## Hither can't find my server

- Hither only sees servers on the TV's own network, on Seerr's usual port, 5055. If yours is elsewhere or on another port, choose
  **Enter an Address** and type it, port included: `192.168.1.20:5056`.
- Check that the TV isn't on a guest Wi-Fi network, which usually can't see the rest of your home.
- **Android 17 or later:** allow **Nearby devices** for Hither, in Android's settings under Apps, Hither, Permissions. Any server
  in your home needs it.

## It found something, but won't sign in

| Hither says | What to do |
|---|---|
| **The email address or password is incorrect.** | Check which way you sign in to Seerr on the web. If you use Plex, Jellyfin or Emby there, choose it on the TV too. |
| **Seerr does not know this account yet.** | Whoever runs the server imports you as a user in Seerr. Then sign in again. |
| **A web login stands in front of this server.** | A TV can't pass a login page such as Authelia's or Cloudflare Access'. At home, use the server's own address, like `192.168.1.10:5055`. |
| **This server's certificate is not valid.** | The server's owner renews it. Hither won't send a password without a valid one. |
| **This server answers only without encryption.** | Type `http://` in front of the address if you're happy to use it that way. It's best kept to your own network. |
| **This server's CSRF protection needs https.** | Use the server's `https` address, or turn CSRF protection off in Seerr's network settings. |

## Hither cannot reach the Seerr server

Your sign-in is kept. Check that the server is on, then choose **Try Again**.

## There's no 4K button, or no Issues page

Hither shows only what your account may do on the server. Whoever runs it can change that in Seerr, under Users.

## Something I requested isn't there yet

Hither passes requests to Seerr and shows what Seerr says back. If a request stays on **Requested**, ask whoever runs the server.

## Posters are missing

When your server doesn't keep its own copies of pictures, the TV fetches them from TMDB (`image.tmdb.org`). An ad blocker or
a filter on your network can stop that.

## Updating Hither

Hither doesn't update itself. Download [the latest release](https://github.com/tomdebres/hither/releases/latest) and install it
over the one you have. Your sign-in stays.

## Still stuck?

On the TV, open your account at the top right and choose **Report a Problem with Hither**. Scan the code with your phone and a form
opens with your version and TV filled in.

<img src="../pictures/guide-report.webp" alt="Report a Problem with Hither: a QR code, with the version, device and system it fills in" width="640">

Reports are public, so leave out server addresses and passwords. Without a TV to hand,
[open a report here](https://github.com/tomdebres/hither/issues).
