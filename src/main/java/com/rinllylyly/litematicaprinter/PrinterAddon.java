package com.rinllylyly.litematicaprinter;

import com.rinllylyly.litematicaprinter.modules.PrinterModule;
import meteordevelopment.meteorclient.addons.MeteorAddon;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Modules;

public class PrinterAddon extends MeteorAddon {
    public static final Category CATEGORY = new Category("Litematica");

    @Override
    public void onInitialize() {
        Modules.get().add(new PrinterModule());
    }

    @Override
    public void onRegisterCategories() {
        Modules.registerCategory(CATEGORY);
    }

    @Override
    public String getPackage() {
        return "com.rinllylyly.litematicaprinter";
    }
}
