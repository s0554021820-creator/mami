name: Build APK
on:
  push:
    branches: [ main ]
  workflow_dispatch:

permissions:
  contents: write

jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: 17
      - name: Create signing key once
        run: |
          if [ ! -f mami.keystore ]; then
            keytool -genkeypair -keystore mami.keystore -storepass mamikey123 -keypass mamikey123 -alias mami -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Mami, O=Mami, C=IL"
            git config user.name "mami-bot"
            git config user.email "mami-bot@users.noreply.github.com"
            git add mami.keystore
            git commit -m "Add signing key"
            git push
          fi
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: 8.9
      - run: gradle assembleDebug --stacktrace
        env:
          GROQ_API_KEY: ${{ secrets.GROQ_API_KEY }}
      - uses: actions/upload-artifact@v4
        with:
          name: mami-debug-apk
          path: app/build/outputs/apk/debug/app-debug.apk
