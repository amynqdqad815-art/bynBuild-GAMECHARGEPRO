GAME CHARGE PRO - Android (Kotlin, SQLite local, no Firebase, no external API)

1) Open this folder in Android Studio (or CodeAssist) and let Gradle sync, then Run.
2) Admin panel: long-press the store name on the home screen.
   First time: create your admin password (stored only as a salted hash).
3) Admin > Payment methods: fill in your BaridiMob / CCP info and enable them.
4) Admin > Games: edit the example games, packages and prices.

Orders flow: Pending -> Payment Review -> Paid -> Processing -> Completed (or Rejected).
You do the top-up manually in the game, then press COMPLETED.
