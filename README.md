# mewgenics-DDS

Puts the combat buttons of **Mewgenics** on the bottom screen of the **Anbernic RG DDS**, as large touch buttons, and hides them on the top screen.

This is an unofficial fan project. It is not made, endorsed or supported by the makers of Mewgenics, by Valve, by Anbernic or by the GameNative team. It contains no game files: you need your own copy of the game on Steam.

## What it does

- Shows Move, the basic attack, up to 5 spells, up to 7 passives, up to 5 items and End Turn on the bottom screen.
- Passes a tap on such a button on to the game on the top screen.
- Leaves the game's own explanations (tooltips) readable on the top screen.
- Hides the buttons when no fight is on screen, and in the pause menu.

The app does not change the game or your saves. GameNative and the game stay as they are.

## What you need

- An Anbernic RG DDS with Android 14 or newer (made and tested on Android 16).
- [GameNative](https://github.com/utkarshdalal/GameNative) with Mewgenics installed through Steam (tested with GameNative 1.4.2 and game version 1.1.21239).
- In GameNative: a screen size of 1200x720 for Mewgenics, and *Touchscreen Mode* on in the in-game controller menu.

## Setup

1. Install the APK from the [releases](../../releases) page.
2. Open **Mewgenics DS**. The first time it asks you to turn on the accessibility service "Mewgenics onderscherm". On a sideloaded app Android may first want you to allow restricted settings in the app's info page.
3. Open **Mewgenics DS** again. It starts Mewgenics in GameNative, and the buttons appear in the first fight.

After updating the app, open it once. If GameNative then shows a play sign, tap it to continue the game.

## About the accessibility service

The service is needed to see which buttons the game shows and to pass your taps on. It takes pictures of the GameNative window only, about three per second, and only after you started the game through this app. Pictures are read in memory and thrown away. Nothing is saved or sent: the app does not even ask for the internet permission.

Taps are passed on only while a fight is recognised. That matters, because on the save slot screen the button that deletes a save is in the same place.

## Limits

- Made for the screens of the RG DDS only. Positions are fixed for a 1200x720 picture.
- A game update that moves the combat buttons can break the recognition.
- Texts in the app and the comments in the code are in Dutch.
- Back up your saves. Use at your own risk.

## Building

`build.sh` builds the APK without Gradle. It is written for Git Bash on Windows and expects a JDK (17 or newer) and the Android SDK (platform 36, build-tools 36.0.0). It signs with your own Android debug key, so Android will not install your build over the one from the releases page; uninstall that one first.

| File | Role |
| --- | --- |
| `Start.java` | Starts the game, explains the setup |
| `Balk.java` | The service: pictures, bottom screen, covers, taps |
| `Lezer.java` | Recognises buttons and tooltips and cuts the buttons out |
| `Knop.java` | Places and shapes of the buttons |
| `Beeldvak.java` | Edge measurements |
| `res/raw/*.bin` | Small edge profiles to recognise End Turn and Move |

Written with the help of Claude Code.

## License

[MIT](LICENSE). This covers the code in this repository, not Mewgenics, its name or its artwork.
