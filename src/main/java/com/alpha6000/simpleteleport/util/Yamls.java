package com.alpha6000.simpleteleport.util;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;

public final class Yamls {
    private Yamls() {
    }

    /**
     * Unlike YamlConfiguration.loadConfiguration, a broken file throws instead of reading as empty,
     * so a reload can keep the old data rather than wiping it.
     */
    public static YamlConfiguration load(File file) throws IOException, InvalidConfigurationException {
        YamlConfiguration yaml = new YamlConfiguration();
        if (file.exists()) {
            yaml.load(file);
        }
        return yaml;
    }
}
