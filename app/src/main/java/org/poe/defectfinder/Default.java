package org.poe.defectfinder;

import org.poe.defectfinder.entities.Defects;

import java.util.List;

public class Default {
    //модификторы csv
    public static String ADD_MODIFICATOR = "add";
    public static String EDIT_MODIFICATOR = "edit";
    public static String CONFIRM_MODIFICATOR = "confirm";

    //повторна відправка вже вигруженого листка (остання колонка csv)
    public static final String RESEND_MARKER = "E";
    //скільки часу після першої відправки листок можна редагувати
    public static final long EDIT_WINDOW_MS = 24 * 60 * 60 * 1000L;

    //модификатор обходного листа
//    public static String FIND_DEFECT = "find";
//    public static String REMOVE_DEFECT = "clear";

    //опори/прольоти є тільки у ліній
    public static boolean hasSupports(int rawResource) {
        return rawResource != R.raw.tp && rawResource != R.raw.ps && rawResource != R.raw.kl;
    }

    //"Відсутні дефекти на об'єкті": F0 - лінії 0,4-10 і ТП, R0 - лінії 35, NN0 - ПС
    public static boolean isNoDefects(String defectName) {
        if (defectName == null) return false;
        String code = defectName.trim().split(" ")[0];
        return code.equals("F0") || code.equals("R0") || code.equals("NN0");
    }

    public static boolean isH31(String defectName) {
        return defectName != null && defectName.startsWith("Н31");
    }

    //ТП: якщо тепловізором виявлено дефекти, в листі обов'язково має бути Н31 (листи виправлення не обмежуємо)
    public static boolean isH31Missing(int rawResource, String modificator, boolean thermalDone, boolean defectsFound, List<Defects> defects) {
        if (rawResource != R.raw.tp || CONFIRM_MODIFICATOR.equals(modificator) || !thermalDone || !defectsFound) return false;
        for (Defects d : defects) {
            if (isH31(d.getDefectName())) return false;
        }
        return true;
    }

    public static boolean isHighVoltage(int rawResource) {
        return rawResource == R.raw.line35 || rawResource == R.raw.ps;
    }
}
