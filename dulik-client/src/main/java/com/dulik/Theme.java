package com.dulik;

/** Цвета акцента меню. Кнопка Themes переключает. */
final class Theme {
    static final int[] C = {0xFF8C6CFF, 0xFF4C9BFF, 0xFF3DDC84, 0xFFFF5470, 0xFFFF7AC8};
    static final String[] N = {"Violet", "Blue", "Green", "Red", "Pink"};
    static int i;
    private Theme() {}
    static int acc() { return C[i]; }
}
