package com.example.camera

enum class FlashMode {
    OFF,    // 4. Vypnutý (východiskový stav)
    ON,     // 1. Krátky záblesk pri expozícii
    AUTO,   // 2. Automatický záblesk podľa svetla (ak je podporovaný)
    TORCH   // 3. Trvalé svetlo (stále svieti)
}