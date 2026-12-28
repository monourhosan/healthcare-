# Core Health

**An Android app that turns the numbers from a simple smartwatch into health advice anyone can understand.**

## Why it was made

A watch measures your body all day, but numbers alone don't say much. Is a pulse of 62 good? Did I sleep enough? Should I rest today?

Our mission is to answer such questions **in plain words**, and to keep your health data **on your own phone**.

## How it works

```mermaid
flowchart TD
    W["⌚ Watch<br>measures day and night"] -->|Bluetooth| A["📱 Core Health<br>compares today with what is usual for you"]
    S["⚖️ Bathroom scale<br>sends your weight"] -->|Bluetooth| A
    A --> T["💬 Clear advice<br>rest, move or sleep more"]
    A -->|only if you allow it| H["🔗 Health Connect<br>shares with other health apps"]
```

1. **Measure:** wear the watch, and step on the scale when you like.
2. **Collect:** the app fetches the readings over Bluetooth.
3. **Compare:** it learns what is usual for *you* and notices changes.
4. **Explain:** it tells you in simple words what stands out and what to do next.

## What it tells you

| You want to know | The app looks at | You get |
|---|---|---|
| How ready am I today? | Sleep, heart rate, yesterday's effort | One word: Rest, Easy, Steady or Push |
| Did I sleep well? | Length, stages and regular bedtimes | A score out of 100, with tips |
| Do I move enough? | Steps, walks and workouts | Active minutes and the next small goal |
| What helps me sleep? | Your own nights, with and without a habit | An honest answer after four weeks |
| How much energy do I burn? | Steps, weight and heart rate | Calories for every hour |
| Is my weight changing? | Scale and tape measure | A trend, with estimated body fat |
| What does the watch know right now? | Everything it has measured | All values on one page, with one tap |
| Is something unusual? | Night heart rate | An early notice to take it easy |

## Good to know

- **Private:** no account and no ads. The app itself has no internet access.
- **Safe:** a backup keeps your whole history in one file.
- **Works with:** Android 10 or newer, the XINJI-C1 / CORE C1 watch, and Bluetooth scales made for the OKOK International app.
- **Not a medical device:** many values are estimates. If you feel unwell, ask a doctor.

*For developers: [technical notes](docs/TECHNICAL_NOTES.md) · [health plan and research](docs/HEALTH_PLAN.md)*
