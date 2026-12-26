# Palantir Client

Android-приложение «Palantir»: альбомный мини-монитор для ПК.

## Сборка

```powershell
.\gradlew.bat assembleDebug
```

APK: `app\build\outputs\apk\debug\app-debug.apk`

## Подключение

1. Запустите Python-сервер из корня репозитория (`python main.py` или `start_hidden.vbs`).
2. **USB** (по умолчанию): включите отладку по USB. Сервер сам делает `adb reverse tcp:8765 tcp:8765`. Приложение открывает `ws://127.0.0.1:8765/ws`.
3. **Wi-Fi**: телефон и ПК в одной сети. Сначала используется последний IP, затем UDP-поиск `DISCOVER_DESK_MONITOR` на порт `8766`.

На главном экране можно переключить USB / Wi-Fi, смотреть CPU, RAM, сеть, уведомления Windows и управлять плеером.
