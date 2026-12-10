# OUTBROKER — Complete Windows 10/11 Local Setup Guide

This guide walks you step by step — click by click, with zero technical jargon — to download **OUTBROKER** onto your **Windows 10 or Windows 11** laptop and run **all four parts locally**:

1. **PostgreSQL + PostGIS Database** (inside Docker Desktop, port `5432`)
2. **Spring Boot Backend API** (inside Docker Desktop, port `8080`)
3. **React Admin Web Dashboard** (inside Docker Desktop, port `8081`)
4. **Android Customer App** (inside Android Studio's built-in Phone Emulator)

---

## Honest Verification Status (Read This First)

Every command, file name, port, environment variable, and URL in this guide was verified directly against the actual OUTBROKER source code. To be 100% transparent, here is what has and has **not** been tested yet:

| Component / Flow | Current Status | Honest Details |
| :--- | :--- | :--- |
| **Docker Compose (`fullstack` profile), Backend & Admin Web Dockerfiles, Nginx CSP, Flyway migrations `V1`–`V7`, Admin bootstrap, Android network security config, `.env.docker` secret isolation** | **Verified in source code** | Directly inspected in the repository files; **not runtime-tested** in the cloud workspace because Docker and Maven are not installed there. |
| **Android Customer App compilation & JVM/Robolectric unit tests** | **Verified by successful build & unit tests** | Debug APK builds cleanly and `45/45` JVM/Robolectric unit tests pass; **not runtime-tested** against a live backend server yet. |
| **Admin Web TypeScript/Vite bundle & mocked UI unit tests** | **Verified by successful build & mocked unit tests** | Production bundle compiles cleanly and `19/19` mocked Vitest unit tests pass; **not runtime-tested** against a live backend server yet. |
| **Live PostgreSQL/PostGIS startup, Flyway `V1`–`V7` execution, Backend Maven build/tests, live Customer Registration, Email OTP, Forgot/Reset Password, and live Admin Web Login** | **Untested / Pending your local runtime test** | You will be testing these live for the first time on your Windows laptop using the checklist in **Part 6**. |

### Important Limitations Already Known in the Current Repository
- **Email OTP & Forgot-Password emails will not send in Docker Compose yet:** The current `docker-compose.yml` does not pass `MAIL_HOST` / `MAIL_USERNAME` / `MAIL_PASSWORD` SMTP settings into the backend container. Because the backend intentionally blocks unverified customer accounts (`403 Forbidden`) from submitting, editing, deleting, or reporting properties, you can test registration and login right away, while full Email OTP verification requires SMTP configuration.
- **Local verification photos in `dev` mode are temporary across container rebuilds:** Without S3/R2 storage keys, uploaded live verification photos save inside the backend container at `./.outbroker-private-storage` (no Docker volume is mounted for that folder yet). PostgreSQL database rows **are** preserved in the `outbroker_pgdata` volume.
- **Partial feature sync:** Several Android actions (favourites, enquiries, scheduled visits, property document uploads, property edit/delete/report) currently store data in the phone's local Room database rather than syncing to the backend, and a few Admin Web moderator RBAC endpoints/module keys still have route mismatches with the backend.

---

## How Everything Connects on Your Laptop

```text
┌────────────────────────────────────────────────────────────────────────────┐
│                         YOUR WINDOWS 10/11 LAPTOP                          │
│                                                                            │
│  ┌──────────────────────────────┐     ┌─────────────────────────────────┐  │
│  │   Android Studio Emulator    │     │   Chrome or Edge Browser        │  │
│  │   OUTBROKER Android App      │     │   OUTBROKER Admin Web           │  │
│  │   (uses debug.keystore)      │     │   http://localhost:8081         │  │
│  └──────────────┬───────────────┘     └────────────────┬────────────────┘  │
│                 │ http://10.0.2.2:8080/api/v1/         │                   │
│                 │ (Emulator shortcut to your laptop)   │                   │
│                 ▼                                      ▼                   │
│  ┌──────────────────────────────────────────────────────────────────────┐  │
│  │  DOCKER DESKTOP  (--env-file .env.docker --profile fullstack)        │  │
│  │                                                                      │  │
│  │  ┌──────────────────────┐     ┌───────────────────────────────────┐  │  │
│  │  │ admin-web (Nginx)    │────▶│ backend (Spring Boot / Java 21)   │  │  │
│  │  │ Host port 8081       │     │ Host port 8080                    │  │  │
│  │  └──────────────────────┘     │ Health: /api/v1/health            │  │  │
│  │                               └─────────────────┬─────────────────┘  │  │
│  │                                                 ▼                    │  │
│  │                               ┌───────────────────────────────────┐  │  │
│  │                               │ postgres (PostGIS 16)             │  │  │
│  │                               │ Host port 5432 + volume           │  │  │
│  │                               └───────────────────────────────────┘  │  │
│  └──────────────────────────────────────────────────────────────────────┘  │
└────────────────────────────────────────────────────────────────────────────┘
```

---

## Part 1 — Download and Unzip OUTBROKER on Windows

### Step 1.1: Download the project ZIP from Google AI Studio
1. Look at the **top-right corner** of the Google AI Studio page where your OUTBROKER project is open.
2. Click the **Download / Export** icon (or the **three dots `⋮` / Settings** menu next to it) and choose **Download ZIP** (or **Export as ZIP**).
3. Wait a few seconds for your browser to finish downloading the `.zip` file. You will see it finish in the **top-right corner** of Chrome/Edge (the small downward arrow icon).

### Step 1.2: Unzip it to a clean folder (`C:\outbroker`)
> **Why `C:\outbroker`?** Putting the project inside OneDrive or a folder with spaces in its name often breaks Android Gradle builds on Windows. `C:\outbroker` keeps everything short and trouble-free.

1. Click the **yellow Folder icon (File Explorer)** on the bottom Windows taskbar.
2. On the **left sidebar**, click **Downloads**.
3. Find the downloaded `.zip` file (for example `outbroker.zip`).
4. **Right-click** the `.zip` file and click **Extract All...**.
5. In the text box that asks *"Files will be extracted to this folder"*, delete what is written there and type:
   ```text
   C:\outbroker
   ```
6. Click the **Extract** button at the bottom-right of that pop-up window.
7. When extraction finishes, open `C:\outbroker` and check what is inside:
   - You **should** immediately see files like `docker-compose.yml`, `settings.gradle.kts`, `debug.keystore.base64`, and folders `app`, `outbroker-backend`, and `outbroker-admin-web`.
   - **Check for a double folder!** If `C:\outbroker` only contains **one** folder inside it (for example `C:\outbroker\outbroker\docker-compose.yml`), open that inner folder, press `Ctrl + A` to select everything, press `Ctrl + X` to cut, go back up one level into `C:\outbroker`, and press `Ctrl + V` to paste so `docker-compose.yml` sits directly inside `C:\outbroker`.

---

## Part 2 — Install Only Two Free Apps on Windows

You do **not** need to install Java, Maven, PostgreSQL, or Node.js separately — **Docker Desktop** handles all of those automatically for the database, backend, and admin website. You only need:
1. **Docker Desktop for Windows**
2. **Android Studio for Windows**

### Step 2.1: Install Docker Desktop for Windows
1. Open Chrome or Edge and go to:  
   `https://www.docker.com/products/docker-desktop/`
2. Click the blue **Download Docker Desktop** button and pick **Download for Windows - AMD64** (pick **ARM64** only if your laptop is a Snapdragon/ARM Windows laptop).
3. When the download finishes, click the file (`Docker Desktop Installer.exe`) in your browser's **top-right downloads popup** (or open **Downloads** in File Explorer and double-click it).
4. If Windows asks *"Do you want to allow this app to make changes to your device?"*, click **Yes**.
5. On the configuration screen, make sure **Use WSL 2 instead of Hyper-V (recommended)** is **checked**, then click **OK**.
6. Wait for installation to finish, then click **Close and restart** (your laptop will reboot).
7. After Windows restarts:
   - Click the **Windows Start button** (bottom taskbar), type `Docker Desktop`, and click **Docker Desktop**.
   - Click **Accept** on the service agreement.
   - If it asks you to sign in, you can click **Continue without signing in** (bottom of the screen) and skip any survey.
   - Look at the **bottom-left corner** of the Docker Desktop window: wait until the little status bar turns **green** and says **Engine running** (you will also see a tiny whale icon in the **bottom-right corner** of your Windows taskbar near the clock).
   - Leave Docker Desktop running in the background.

### Step 2.2: Install Android Studio for Windows
1. Open Chrome or Edge and go to:  
   `https://developer.android.com/studio`
2. Click the green **Download Android Studio** button in the middle of the page.
3. Scroll down the terms pop-up, check **"I have read and agree with the above terms and conditions"**, and click the blue **Download Android Studio** button.
4. Double-click the downloaded installer file (`.exe`). Click **Yes** if Windows asks for permission.
5. Click **Next** through the installer keeping all default checkboxes selected (make sure **Android Virtual Device** stays checked), click **Install**, and click **Finish** with **Start Android Studio** checked.
6. The first time Android Studio opens, the Setup Wizard appears:
   - Choose **Standard** installation type and click **Next**.
   - Accept the license agreements when prompted and click **Finish**.
   - Wait for it to download the Android SDK components (a few minutes), then click **Finish**.

---

## Part 3 — One-Time Setup Inside `C:\outbroker` (2 Small Steps)

Before starting the servers or opening Android Studio, do these **two one-time steps** inside `C:\outbroker`.

### How to open Windows Terminal inside `C:\outbroker`
1. Open **File Explorer** (yellow folder icon on your bottom taskbar).
2. Click the address bar at the top, type `C:\outbroker`, and press **Enter**.
3. **Right-click on any empty white space** inside the `C:\outbroker` folder (not on a file):
   - **Windows 11:** Click **Open in Terminal**.
   - **Windows 10:** Hold the `Shift` key on your keyboard, **right-click** empty white space, and click **Open PowerShell window here**.
4. A dark blue or black command window will open showing `PS C:\outbroker>`. Keep this window open!

### Step 3A — Create Your Local Backend Secret File (`.env.docker`)

> **Why `.env.docker` and NEVER `.env`?**  
> The Android Gradle build (`app/build.gradle.kts`) automatically reads any root `.env` file into the Android app's `BuildConfig`. Putting your database password, JWT secret, and admin password in **`.env.docker`** instead guarantees those server secrets **never** leak into the Android APK.
>
> **Git safety reminder:** `.gitignore` in the current repository does **not** yet list `.env.docker`. Never commit or push `.env.docker` to GitHub!

> **No default admin password exists in the codebase:**  
> OUTBROKER creates the **single** `ADMIN` account automatically on startup using the exact `OUTBROKER_ADMIN_EMAIL` and `OUTBROKER_ADMIN_PASSWORD` you type below. On your first login to the Admin Web Dashboard, the backend will ask you to change that password (`mustChangePassword = true`).

1. Copy the entire block below, paste it into your `PS C:\outbroker>` terminal window, **replace the 4 example values with your own chosen local values**, and press **Enter**:

   - `DB_PASSWORD`: any local database password you choose (example: `LocalPgPass2026!`)
   - `JWT_SECRET`: **MUST be at least 32 characters long** (example: 40+ random letters and numbers)
   - `OUTBROKER_ADMIN_EMAIL`: any email you want for your local admin login
   - `OUTBROKER_ADMIN_PASSWORD`: **at least 12 characters**, with uppercase, lowercase, number, and symbol (bootstrap requires at least 8 characters, and password rotation checks strong passwords)

   ```powershell
   @'
   DB_PASSWORD=ChangeMeLocalDbPass2026!
   JWT_SECRET=ChangeMeToARandomSecretStringAtLeast32CharsLong2026!
   OUTBROKER_ADMIN_EMAIL=admin@outbroker.local
   OUTBROKER_ADMIN_PASSWORD=ChangeMeAdmin!2026
   '@ | Set-Content -Path ".env.docker" -Encoding UTF8
   ```

2. If you want to view or edit the file visually in Notepad, run:
   ```powershell
   notepad .env.docker
   ```
   Edit the 4 values, press `Ctrl + S` to save, and close Notepad.

3. Check that the file is named `.env.docker` (and **not** `.env.docker.txt`) by running:
   ```powershell
   dir .env.docker
   ```
   You should see `.env.docker` listed.

### Step 3B — Create `debug.keystore` for Android Studio (Required Once on Windows)

> **Why is this required?**  
> `app/build.gradle.kts` signs debug builds with `C:\outbroker\debug.keystore`. That binary file is excluded from Git and instead shipped as a text file named `debug.keystore.base64`. Running this one command turns it back into `debug.keystore`.

1. In the **same** `PS C:\outbroker>` terminal window, copy-paste this single line and press **Enter**:
   ```powershell
   [IO.File]::WriteAllBytes("debug.keystore", [Convert]::FromBase64String((Get-Content -Raw "debug.keystore.base64")))
   ```
2. Verify it worked by running:
   ```powershell
   dir debug.keystore
   ```
   You should see `debug.keystore` listed (about 2 KB in size).

---

## Part 4 — Start Database, Backend & Admin Web in One Command

Make sure **Docker Desktop** is open and showing green **Engine running** in its bottom-left corner.

1. In your `PS C:\outbroker>` terminal window, copy-paste this exact command and press **Enter**:
   ```powershell
   docker compose --env-file .env.docker --profile fullstack up --build
   ```
2. **Be patient on the very first run!** Docker will download PostgreSQL/PostGIS, Java 21 + Maven libraries, and Node 22 + Nginx, then build both the backend and admin dashboard. This first build typically takes **3 to 10 minutes** depending on your internet speed.
3. Watch the scrolling text in the terminal:
   - Wait until you see lines saying the Spring Boot application started on port `8080` (for example `Started OutbrokerApplication in ... seconds`) and Nginx started for `admin-web`.
   - **Leave this terminal window open!** Closing it stops your backend.

### Step 4.1: Check That Backend & Admin Web Are Alive in Your Browser
1. Open Chrome or Edge and visit:
   ```text
   http://localhost:8080/api/v1/health
   ```
   **What you should see:** A small JSON response containing `"status":"UP"` and `"service":"outbroker-api"`.  
   *(Optional: `http://localhost:8080/actuator/health` is also enabled.)*

2. Open a second browser tab and visit:
   ```text
   http://localhost:8081
   ```
   **What you should see:** The **OUTBROKER Admin Web Dashboard** login screen!

---

## Part 5 — Run the Android App on Android Studio's Built-In Phone Emulator

You do **not** need to edit any URL or Android code:
- `.env.example` already configures `OUTBROKER_API_BASE_URL=http://10.0.2.2:8080/api/v1/`.
- Inside Android Studio's built-in emulator, `10.0.2.2` automatically routes to `localhost` on your Windows laptop.
- `network_security_config.xml` already allows local HTTP connections specifically to `10.0.2.2`, `localhost`, and `127.0.0.1`.

### Step 5.1: Open `C:\outbroker` in Android Studio
1. Open **Android Studio**.
2. On the Welcome screen, click the **Open** button (top-right area of the Welcome window).  
   *(If Android Studio already opened another project, click **File** in the **top-left menu bar** → **Open...**.)*
3. In the folder picker, select `C:\outbroker` and click **OK**.
4. If a pop-up asks *"Trust and Open Project 'outbroker'?"*, click **Trust Project**.
5. Look at the **bottom-right corner** of Android Studio: you will see a progress bar saying **Gradle Sync** / **Building Gradle project model**.
   - **Wait until that progress bar completely disappears!** The very first sync takes **3 to 8 minutes** while Gradle downloads Android libraries.
   - If the Build output shows a warning saying `google-services.json` is missing, **ignore it** — the project is configured with `MissingGoogleServicesStrategy.WARN`, so it will still compile cleanly.

### Step 5.2: Create a Virtual Phone (One Time Only)
1. Look along the **right edge (vertical icon bar)** of Android Studio.
2. Click **Device Manager** (the icon that looks like a small phone with an Android robot head).
3. At the top of the Device Manager panel, click the **`+` (Create Virtual Device)** button.
4. Under **Phone**, click **Pixel 8**, then click **Next** (bottom-right).
5. On the **System Image** screen, pick the top recommended Android release (for example **API 35** or **API 36**).
   - If there is a small **download arrow** next to its name, click the download arrow and wait for the download to finish, then click **Finish**.
6. Click **Next**, then click **Finish** (bottom-right). Your **Pixel 8** virtual phone now appears in the Device Manager list.

### Step 5.3: Launch OUTBROKER on the Virtual Phone
1. Look at the **top toolbar** of Android Studio (near the middle-right):
   - Make sure the app dropdown says **`app`**.
   - Make sure the device dropdown next to it shows **`Pixel 8 API ...`**.
2. Click the **green Play triangle (`▶`)** button right next to the device dropdown!
3. Watch the **bottom-right corner** while Gradle builds the APK and starts the Pixel 8 emulator (first boot takes 1–2 minutes).
4. Once the virtual phone boots, the **OUTBROKER** app will open automatically on the screen!

---

## Part 6 — First Live Verification Checklist on Your Laptop

Since Docker and the backend were not runtime-executed in the cloud workspace, use this short checklist to verify everything live on your laptop:

1. **Confirm the old connection error is gone (Android Emulator):**
   - In the Android app login screen, type any random email and random password and tap **Sign In**.
   - **Expected result:** You should **no longer** see *"Cannot reach the OUTBROKER server at http://10.0.2.2:8080/api/v1/"*. Instead, the server should reply with an authentication error (such as invalid email or password).
2. **Test Customer Registration (Android Emulator):**
   - Tap **Register / Create Account** and create a new customer account.
   - **Honest note about Email OTP:** Because `docker-compose.yml` does not forward SMTP (`MAIL_*`) settings yet, verification emails and forgot-password emails will not arrive in an inbox by default, and unverified customer accounts are intentionally blocked (`403`) from submitting, editing, deleting, or reporting properties.
3. **Test Admin Web Login (Chrome / Edge at `http://localhost:8081`):**
   - Enter the exact `OUTBROKER_ADMIN_EMAIL` and `OUTBROKER_ADMIN_PASSWORD` you placed in `.env.docker`.
   - **Expected result:** On your very first sign-in, the backend sets `mustChangePassword = true` and prompts you to set a new strong password (12+ chars with uppercase, lowercase, number, and symbol).
   - After changing your password, routine restarts of Docker Compose will **keep** your new password (the backend never overwrites it unless `OUTBROKER_ADMIN_PASSWORD_RESET=true` is explicitly added).

---

## Part 7 — Daily Start & Stop Cheat Sheet + Windows Troubleshooting

### Stopping Everything Safely (Keeps Your Database Data!)
1. Click the PowerShell terminal where Docker is running and press **`Ctrl + C`** once to stop the live logs.
2. Run:
   ```powershell
   docker compose --env-file .env.docker --profile fullstack down
   ```
   > **WARNING:** **Never** add `-v` at the end (`down -v`), because `-v` permanently deletes the `outbroker_pgdata` PostgreSQL database volume and wipes your local data!
3. In Android Studio, click the **red Stop square (`■`)** on the top toolbar to stop the Android app.

### Starting Everything Again Tomorrow (Much Faster — No Rebuild Needed!)
1. Make sure **Docker Desktop** is open and green (**Engine running**).
2. Open PowerShell inside `C:\outbroker` and run:
   ```powershell
   docker compose --env-file .env.docker --profile fullstack up
   ```
   *(Notice `--build` is omitted, so it starts in seconds! Add `--build` again only after you change backend or admin-web code.)*
3. Open **Android Studio** and click the **green Play triangle (`▶`)**.

---

### Common Windows Problems & Exact Fixes

| Problem You See | Exact Fix |
| :--- | :--- |
| **`error during connect ... dockerDesktopLinuxEngine`** | Docker Desktop is not running yet. Open **Docker Desktop** from the Start Menu and wait until the bottom-left bar says **Engine running** in green, then retry the command. |
| **Docker says WSL 2 is missing or outdated** | Click the Windows Start button, type `PowerShell`, right-click **Windows PowerShell** → **Run as administrator**, run `wsl --install` (or `wsl --update`), and restart your laptop. |
| **`Bind for 0.0.0.0:8080 failed: port is already allocated`** (or port `8081` / `5432`) | Another app on your laptop is already using that port. In PowerShell run `netstat -ano | findstr :8080` to find the PID (last column), open **Task Manager** (`Ctrl + Shift + Esc`) → **Details** tab, find that PID, and end the conflicting process (or close any other local PostgreSQL/server). |
| **Android Studio build fails saying `debug.keystore` not found** | You skipped Step 3B or ran it outside `C:\outbroker`. Open PowerShell in `C:\outbroker` and run `[IO.File]::WriteAllBytes("debug.keystore", [Convert]::FromBase64String((Get-Content -Raw "debug.keystore.base64")))`, then click **Sync Project with Gradle Files** (elephant icon in top-right of Android Studio). |
| **Android Emulator STILL says `Cannot reach http://10.0.2.2:8080/api/v1/`** | 1) Open Chrome on Windows and check `http://localhost:8080/api/v1/health` — if that fails, your Docker backend isn't running yet.<br>2) Make sure you are running on the **Android Studio Emulator** (not a real phone plugged in by USB — `10.0.2.2` only works inside the emulator).<br>3) Make sure you did not accidentally put a broken `OUTBROKER_API_BASE_URL` inside a root `.env` file. |
| **Docker says `.env.docker` not found** | Windows Notepad sometimes adds `.txt` secretly. Run `dir .env*` in `C:\outbroker`. If you see `.env.docker.txt`, rename it by running `Rename-Item .env.docker.txt .env.docker`. |
| **Gradle Sync or Docker first build feels frozen** | The first download pulls hundreds of MB of Java/Node/Android dependencies. Wait until the progress bar finishes or check your internet connection. |

---

## Optional Future Infrastructure Improvements (Not Applied Yet)

No application code, Docker files, or `.gitignore` rules were modified when creating this guide. Whenever you want to add them later, these three small optional improvements make local Docker testing even smoother:
1. Add `.env.docker` to `.gitignore` so local Docker secrets can never be committed to Git by mistake.
2. Forward optional `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, and `MAIL_FROM` variables into the `backend` service in `docker-compose.yml` so you can test real Email OTP and Forgot-Password emails inside Docker.
3. Mount a named Docker volume for `./.outbroker-private-storage` in `docker-compose.yml` so locally uploaded live verification photos survive container rebuilds.
