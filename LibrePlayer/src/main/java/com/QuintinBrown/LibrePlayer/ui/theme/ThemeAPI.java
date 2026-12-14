package com.QuintinBrown.LibrePlayer.ui.theme;

import java.io.IOException;
import java.nio.file.Path;

import com.google.gson.JsonArray;

public class ThemeAPI {

    private final ThemeManager themeManager;

    public ThemeAPI(ThemeManager themeManager) {
        this.themeManager = themeManager;
    }

    public String getAvailableThemes() {
        JsonArray themes = new JsonArray();
        try {
            for (Path themePath : themeManager.getAvailableThemes()) {
                themes.add(themePath.toString());
            }
        } catch (IOException e) {
            throw new RuntimeException("Failed to retrieve themes", e);
        }

        return themes.toString();
    }

    public String getCurrentTheme(){return themeManager.getCurrentTheme();}

    public void setTheme(String themeName) {
        try {
            themeManager.setTheme(themeName);
        } catch (IOException e) {
            throw new RuntimeException("Failed to load theme: " + themeName, e);
        }
    }
}
