# Adapter and car compatibility

CarToon talks to Bluetooth OBD-II adapters that understand the standard ELM327 commands (STN-based ones like OBDLink do too). It works over Bluetooth LE and Bluetooth Classic. **Wi-Fi adapters are not supported.**

**Status key:** ✅ confirmed by a CarToon user · 🟢 should work (uses ELM327 commands, not tested by us) · 🟡 experimental · 🔴 not expected to work

## Adapters by brand

| Brand / model | Status | Notes |
|---|---|---|
| Vgate iCar Pro BLE (shows as IOS-Vlink) | ✅ | Developer's own adapter, 2001 Chevy S-10 |
| OBDLink CX (BLE) | 🟢 | Uses a standard FFF0 serial channel |
| OBDLink LX / MX+ (Classic) | 🟢 | Pair in Android Bluetooth settings first |
| Veepeak BLE / BLE+ | 🟢 | BLE+ also offers Classic; the plain BLE is ELM327 v1.4 commands |
| Viecar, LELink, Tonwon, Foseal, Nexas | 🟢 | Generic ELM327 BLE |
| Kiwi 3 / 4 | 🟢 | |
| BAFX, other Classic ELM327 | 🟢 | Pair first |
| Cheap "mini ELM327" clones | 🟡 | Often limited commands, drop the connection, or only support some protocols |
| Carista (white "OBD Scanner") | 🟡 | Some units answer ELM327-style over BLE, some don't. Please report results |
| Carista EVO | 🟡 | Probably locked to Carista's own app. Please report results |
| BlueDriver | 🟡 | Reported to work only with its own app. CarToon tries anyway |
| FIXD | 🟡 | Reported to work only with its own app. CarToon tries anyway |
| Professional scan-tool dongles (Autel, Launch, Thinkcar, Foxwell and similar) | 🔴 | Usually locked to their own app |
| Any Wi-Fi OBD adapter | 🔴 | Not supported |

Tried one that isn't listed? If it doesn't connect, CarToon offers a report. Open an issue with the adapter name and the result so it can be added.

## Cars by protocol

The adapter handles the car's network. CarToon tries automatic detection first, then every protocol one by one:

| Protocol | Typically |
|---|---|
| CAN 11-bit and 29-bit, 500k and 250k | Most cars from 2008 (required in the US); many from ~2003 |
| ISO 14230-4 (KWP2000) fast and slow init | Many Asian and European cars before ~2008 |
| ISO 9141-2 | Many Chrysler, European and Asian cars before ~2008 |
| SAE J1850 VPW | GM before ~2008 (the S-10 test truck) |
| SAE J1850 PWM | Ford before ~2008 |

Older slow-init cars (ISO 9141, KWP) can take 10 to 15 seconds to answer.

## What works on every car

The standard OBD-II set: live sensors the car reports, trouble codes, freeze frame, smog readiness, VIN where available. BMW, Audi, VW, Toyota and others also have brand-specific data that CarToon does not read yet. CarToon is read-only: it does no coding or module programming.

## Not working?

1. Ignition on (engine can be off), adapter pushed in fully.
2. For Classic adapters: paired in Android Bluetooth settings.
3. Tap **Try Again** when CarToon asks. If it still fails, use **Yes, Open GitHub** to send the report. It includes the adapter name, Bluetooth service list and the replies to each protocol. It never includes the Bluetooth address or full VIN.
