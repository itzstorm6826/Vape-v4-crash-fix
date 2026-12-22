package grinch.mobile.module;

import java.util.ArrayList;
import java.util.List;

public final class ModuleManager {
    private final List<Module> modules = new ArrayList<>();

    public void register(Module module) {
        modules.add(module);
    }

    public List<Module> all() {
        return modules;
    }

    public List<Module> byCategory(Category category) {
        List<Module> out = new ArrayList<>();
        for (Module m : modules) {
            if (m.category == category) out.add(m);
        }
        return out;
    }

    public Module byId(String id) {
        for (Module m : modules) {
            if (m.id.equals(id)) return m;
        }
        return null;
    }

    public boolean isEnabled(String id) {
        Module m = byId(id);
        return m != null && m.isEnabled();
    }
}
