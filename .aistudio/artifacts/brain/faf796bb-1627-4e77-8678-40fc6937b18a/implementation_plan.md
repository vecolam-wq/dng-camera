# Plán úprav: Oprava orientácie lupy a manuálneho ostrenia (DMF)

## Zhrnutie problému
1. **Otočený obraz v lupe pri landscape**: Pôvodná rotácia o `90°` otočila obraz hore nohami; otočenie opačným smerom (`270°`) obraz narovná do správnej zvislej polohy.
2. **Nefungujúce ostrenie cez lupu a pretrvávajúca automatika**:
   - V `lockFocusForManualDmf()` a `adjustManualFocusDistance()` bolo pridané volanie `setPhysicalCameraKey` pre `CONTROL_AF_TRIGGER`, `CONTROL_AF_MODE` a `LENS_FOCUS_DISTANCE`. Kamera na fyzických snímačoch nepodporuje AF kľúče ako physical keys a vyhadzovala `IllegalArgumentException`, kvôli čomu sa kód prerušil v bloku `catch` a požiadavka `CONTROL_AF_MODE_OFF` s `session.setRepeatingRequest` sa vôbec neodoslala do snímača.
   - V `lockFocusForManualDmf()` bolo odosielané `session.capture(CANCEL)` a ak bola hodnota `lastFocusDistance` rovná `null`, nenastavil sa počiatočný `LENS_FOCUS_DISTANCE`, čím automatika nebola korektne nahradená pevnou hodnotou.

## Postup krokov

1. **CameraScreen.kt**:
   - Zmeniť rotáciu výrezu lupy v landscape z `90f` na `270f` (`postRotate(270f)`).

2. **Camera2RawController.kt**:
   - V `lockFocusForManualDmf()`:
     - Odstrániť `session.capture(CANCEL)` aj nepodporované volania `setPhysicalCameraKey` pre AF kľúče.
     - Zabezpečiť garantovanú počiatočnú dioptriu: ak je `lastFocusDistance == null`, prevziať aktuálny stred rozsahu snímača cez `getMaxFocusDistance()`.
     - Priamo v `builder` nastaviť `CONTROL_AF_MODE = CONTROL_AF_MODE_OFF`, `CONTROL_AF_TRIGGER = IDLE`, vymazať `CONTROL_AF_REGIONS` a zapísať `LENS_FOCUS_DISTANCE`.
     - Aplikovať cez `session.setRepeatingRequest()`.
   - V `adjustManualFocusDistance()`:
     - Odstrániť `setPhysicalCameraKey` pre AF kľúče a posielať manuálny posun `LENS_FOCUS_DISTANCE` a `CONTROL_AF_MODE_OFF` priamo cez hlavný builder.
   - V `takePhoto()`:
     - Vyčistiť nepodporované `setPhysicalCameraKey` pre `CONTROL_AF_MODE` a `LENS_FOCUS_DISTANCE`.

3. **Kompilácia**:
   - Overenie zostavenia projektu nástrojom `compile_applet`.
