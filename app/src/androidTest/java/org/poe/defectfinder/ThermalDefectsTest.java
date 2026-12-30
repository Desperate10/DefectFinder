package org.poe.defectfinder;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.Spinner;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.poe.defectfinder.entities.Defects;
import org.poe.defectfinder.entities.Objects;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;

/** Creating and editing lists: Н31 is required once the thermal inspection found defects. */
@RunWith(AndroidJUnit4.class)
public class ThermalDefectsTest {
    private static final String H31 = "Н31$ Перегрівання контактів (потемніння контактів у РП 0,38кВ)";
    private static final String H32 = "Н32 Пошкодження: контактів (перегоряння, обрив контактів у РП 0,38 кВ)";
    private static final String H41 = "Н41 Пошкодження: рубильника";
    private static final String NAME = "TEST-THERMAL";

    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private ObjectsDatabase db;
    private int objId;

    @Before
    public void setUp() {
        InstrumentationRegistry.getInstrumentation().getUiAutomation()
                .grantRuntimePermission(context.getPackageName(), android.Manifest.permission.CAMERA);
        InstrumentationRegistry.getInstrumentation().getUiAutomation()
                .grantRuntimePermission(context.getPackageName(), android.Manifest.permission.ACCESS_FINE_LOCATION);
        db = App.getInstance().getDatabase();
        objId = newObject(R.raw.tp);
    }

    @After
    public void tearDown() {
        for (Objects o : db.objectsDao().getAllAddEdit()) {
            if (NAME.equals(o.getName())) {
                db.defectsDao().deleteDefectsByObject(o.getId());
                db.objectsDao().delete(o.getId());
            }
        }
    }

    private int newObject(int type) {
        return (int) db.objectsDao().insert(new Objects(Default.ADD_MODIFICATOR, "1", "Плановий", NAME, type, "TEST",
                "Не вигружено", Default.isHighVoltage(type)));
    }

    private void seed(String opr, String defect) {
        db.defectsDao().insert(new Defects(objId, opr, 0, defect, new ArrayList<>(), "note", Default.ADD_MODIFICATOR));
    }

    private Intent intent(Class<?> cls, int type) {
        return new Intent(context, cls).putExtra("objId", objId).putExtra("mod", Default.ADD_MODIFICATOR)
                .putExtra("tabel", "1").putExtra("type", type).putExtra("opr", "").putExtra("oprOr", 0)
                .putExtra("filial", "00");
    }

    private List<String> codes() {
        List<String> out = new ArrayList<>();
        for (Defects d : db.defectsDao().getDefectsByObject(objId)) out.add(d.getDefectName().split(" ")[0]);
        return out;
    }

    private void check(android.app.Activity a, int id, boolean value) {
        ((CheckBox) a.findViewById(id)).setChecked(value);
    }

    @SuppressWarnings("unchecked")
    private static <T> T field(Object target, String name) {
        try {
            Field f = target.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return (T) f.get(target);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** Chooses the defect and presses continue; true if the screen accepted it. */
    private boolean add(int type, String defect, boolean found, boolean photo) {
        boolean[] saved = new boolean[1];
        try (ActivityScenario<DefectActivity> s = ActivityScenario.launch(intent(DefectActivity.class, type))) {
            s.onActivity(a -> {
                if (found) {
                    check(a, R.id.cb_thermal_done, true);
                    check(a, R.id.cb_defects_found, true);
                }
                a.sendInput(defect, ObjectListDialogFragment.REQUEST_CODE_DEFECT);
                ((EditText) a.findViewById(R.id.adds)).setText("note");
                if (photo) DefectFieldAccess.addPhoto(a);
                a.findViewById(R.id.continue_btn).performClick();
                saved[0] = a.isFinishing();
            });
        }
        return saved[0];
    }

    private static class DefectFieldAccess {
        static void addPhoto(Object activity) {
            ArrayList<String> uri = field(activity, "uri");
            uri.add("file:///test.jpg");
        }
    }

    @Test
    public void h31MustBeFirstThenOthersAllowed() {
        assertFalse(add(R.raw.tp, H32, true, false));
        assertFalse("photo is required", add(R.raw.tp, H31, true, false));
        assertTrue(codes().isEmpty());
        assertTrue(add(R.raw.tp, H31, true, true));
        Objects o = db.objectsDao().getObjectById(objId);
        assertTrue(o.isThermalDoneOk() && o.isDefectsFound());
        assertTrue(add(R.raw.tp, H32, false, false));
        assertTrue(add(R.raw.tp, H41, false, false));
        assertFalse("duplicate", add(R.raw.tp, H31, false, true));
        assertEquals(Arrays.asList("Н31$", "Н32", "Н41"), codes());
    }

    @Test
    public void marksSetAfterOtherDefectAreNotSavedWithoutH31() {
        seed("", H32);
        try (ActivityScenario<DefectActivity> s = ActivityScenario.launch(intent(DefectActivity.class, R.raw.tp))) {
            s.onActivity(a -> {
                check(a, R.id.cb_thermal_done, true);
                check(a, R.id.cb_defects_found, true);
            });
        }
        assertFalse(db.objectsDao().getObjectById(objId).isDefectsFound());
        try (ActivityScenario<EditDefect> s = ActivityScenario.launch(intent(EditDefect.class, R.raw.tp))) {
            s.onActivity(a -> {
                check(a, R.id.cb_thermal_done, true);
                check(a, R.id.cb_defects_found, true);
            });
        }
        assertFalse(db.objectsDao().getObjectById(objId).isDefectsFound());
        assertFalse(add(R.raw.tp, H41, true, false));
        assertTrue(add(R.raw.tp, H31, true, true));
        assertTrue(db.objectsDao().getObjectById(objId).isDefectsFound());
    }

    @Test
    public void h31RejectedWhenMarksRemovedAfterChoosing() {
        try (ActivityScenario<DefectActivity> s = ActivityScenario.launch(intent(DefectActivity.class, R.raw.tp))) {
            s.onActivity(a -> {
                check(a, R.id.cb_thermal_done, true);
                check(a, R.id.cb_defects_found, true);
                a.sendInput(H31, ObjectListDialogFragment.REQUEST_CODE_DEFECT);
                ((EditText) a.findViewById(R.id.adds)).setText("note");
                DefectFieldAccess.addPhoto(a);
                check(a, R.id.cb_thermal_done, false);
                a.findViewById(R.id.continue_btn).performClick();
                assertFalse(a.isFinishing());
            });
        }
        assertTrue(codes().isEmpty());
    }

    @Test
    public void noDefectsExcludesOtherDefects() {
        assertTrue(add(R.raw.tp, "F0 відсутні дефекти на об'єкті", false, false));
        assertFalse(add(R.raw.tp, H31, true, true));
        assertFalse(add(R.raw.tp, H32, false, false));
        assertEquals(Arrays.asList("F0"), codes());

        objId = newObject(R.raw.ps);
        assertTrue(add(R.raw.ps, "NN0 Відсутні дефекти на об'єкті", false, false));
        assertFalse(add(R.raw.ps, "MM15* Механічні пошкодження", false, false));
        assertEquals(Arrays.asList("NN0"), codes());

        objId = newObject(R.raw.ps);
        assertTrue(add(R.raw.ps, "MM15* Механічні пошкодження", false, false));
        assertFalse(add(R.raw.ps, "NN0 Відсутні дефекти на об'єкті", false, false));
        assertTrue(add(R.raw.ps, "MM14* Несправність сигнальної індикації", false, false));
        assertEquals(Arrays.asList("MM15*", "MM14*"), codes());
    }

    @Test
    public void savingEditTwiceKeepsOneRecordAndDeleteWorks() {
        seed("", H32);
        seed("", H41);
        try (ActivityScenario<EditDefect> s = ActivityScenario.launch(intent(EditDefect.class, R.raw.tp))) {
            SystemClock.sleep(1500);
            s.onActivity(a -> {
                a.sendInput(H41, 0);
                a.findViewById(R.id.save_defect).performClick();
            });
            SystemClock.sleep(700);
            assertEquals("rename to an existing defect", Arrays.asList("Н32", "Н41"), codes());
            for (int i = 0; i < 2; i++) {
                s.onActivity(a -> {
                    a.sendInput("Н61 Пошкодження: трансформатора струму", 0);
                    a.findViewById(R.id.save_defect).performClick();
                });
                SystemClock.sleep(700);
            }
            assertEquals(Arrays.asList("Н61", "Н41"), codes());
            s.onActivity(a -> a.findViewById(R.id.delete_defect).performClick());
            SystemClock.sleep(1500);
            assertEquals(Arrays.asList("Н41"), codes());
            s.onActivity(a -> assertEquals(H41, ((android.widget.TextView) a.findViewById(R.id.searchableSpinner)).getText().toString()));
            s.onActivity(a -> a.findViewById(R.id.delete_defect).performClick());
            SystemClock.sleep(700);
            assertEquals("the last defect stays", Arrays.asList("Н41"), codes());
        }
    }

    @Test
    public void h31CannotBeRemovedFromSavedListWhileMarksAreSet() {
        db.defectsDao().insert(new Defects(objId, "", 0, H31, new ArrayList<>(Arrays.asList("file:///test.jpg")), "note", Default.ADD_MODIFICATOR));
        seed("", H32);
        db.objectsDao().updateThermalState(objId, true, false, true, false);
        try (ActivityScenario<EditDefect> s = ActivityScenario.launch(intent(EditDefect.class, R.raw.tp))) {
            SystemClock.sleep(1500);
            s.onActivity(a -> {
                assertEquals(H31, ((android.widget.TextView) a.findViewById(R.id.searchableSpinner)).getText().toString());
                a.findViewById(R.id.delete_defect).performClick();
            });
            SystemClock.sleep(700);
            assertEquals("delete", Arrays.asList("Н31$", "Н32"), codes());
            s.onActivity(a -> {
                a.sendInput(H41, 0);
                a.findViewById(R.id.save_defect).performClick();
            });
            SystemClock.sleep(700);
            assertEquals("replace", Arrays.asList("Н31$", "Н32"), codes());

            // removing the marks asks first: "no" keeps everything, "yes" removes Н31 together with the marks
            s.onActivity(a -> check(a, R.id.cb_defects_found, false));
            onView(withText(R.string.no)).perform(click());
            assertEquals(Arrays.asList("Н31$", "Н32"), codes());
            assertTrue(db.objectsDao().getObjectById(objId).isDefectsFound());
            s.onActivity(a -> check(a, R.id.cb_defects_found, false));
            onView(withText(R.string.yes)).perform(click());
            assertEquals(Arrays.asList("Н32"), codes());
            assertFalse(db.objectsDao().getObjectById(objId).isDefectsFound());
            s.onActivity(a -> check(a, R.id.cb_defects_found, true));
            assertFalse(db.objectsDao().getObjectById(objId).isDefectsFound());
        }
    }

    @Test
    public void supportNumberTypedForLineDoesNotReachTp() {
        try (ActivityScenario<CreateListActivity> s = ActivityScenario.launch(intent(CreateListActivity.class, 0))) {
            SystemClock.sleep(1500);
            s.onActivity(a -> {
                ((EditText) a.findViewById(R.id.input_opr)).setText("5");
                ((Spinner) a.findViewById(R.id.line_or_tp_spinner)).setSelection(3);
            });
            SystemClock.sleep(1500);
            android.app.Instrumentation.ActivityMonitor monitor = InstrumentationRegistry.getInstrumentation()
                    .addMonitor(DefectActivity.class.getName(), null, false);
            s.onActivity(a -> {
                HashMap<String, String> tplnr = field(a, "lineToTplnr");
                tplnr.put(NAME, "TEST");
                a.sendInput("1 " + NAME, 0);
                a.findViewById(R.id.continue_btn).performClick();
            });
            android.app.Activity next = monitor.waitForActivityWithTimeout(5000);
            assertEquals("", next.getIntent().getStringExtra("opr"));
            assertEquals(objId, next.getIntent().getIntExtra("objId", -1));
            InstrumentationRegistry.getInstrumentation().runOnMainSync(next::finish);
        }
    }

    @Test
    public void listWithMarksButWithoutH31IsNotSent() {
        seed("", H32);
        db.objectsDao().updateThermalState(objId, true, false, true, false);
        try (ActivityScenario<WatchCreatedLists> s = ActivityScenario.launch(intent(WatchCreatedLists.class, 0))) {
            SystemClock.sleep(1000);
            s.onActivity(a -> {
                List<org.poe.defectfinder.other.Sheet> sheets = field(a, "sheetsList");
                for (int i = 0; i < sheets.size(); i++) {
                    if (sheets.get(i).getId() != objId) continue;
                    try {
                        Method m = WatchCreatedLists.class.getDeclaredMethod("createMenuDialog", int.class);
                        m.setAccessible(true);
                        m.invoke(a, i);
                    } catch (ReflectiveOperationException e) {
                        throw new AssertionError(e);
                    }
                }
            });
            onView(withText(R.string.create_csv)).perform(click());
            // loadImages() fills "files" before sending: it must not have run
            s.onActivity(a -> assertTrue(WatchCreatedListsState.notSent(a)));
        }
        assertFalse(Default.isH31Missing(R.raw.tp, Default.CONFIRM_MODIFICATOR, true, true, new ArrayList<>()));
    }

    private static class WatchCreatedListsState {
        static boolean notSent(WatchCreatedLists a) {
            List<?> files = field(a, "files");
            return files == null || files.isEmpty();
        }
    }
}
