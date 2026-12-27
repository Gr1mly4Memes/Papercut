package gr1mly4memes.papercut.region;

import gr1mly4memes.papercut.PapercutConfig;
import net.minecraft.world.level.chunk.storage.RegionFile;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

public enum EnumRegionFileExtension {
    MCA("mca", "mca", info -> new RegionFile(info.info(), info.filePath(), info.folder(), info.sync())),
    LINEAR("linear_v2", "linear", info -> new PapercutRegionFile(
            info.info(), info.filePath(), info.folder(), info.sync(), PapercutConfig.linearCompressionLevel));

    private final String name;
    private final String argument;
    private final IRegionCreateFunction creator;

    EnumRegionFileExtension(String name, String argument, IRegionCreateFunction creator) {
        this.name = name;
        this.argument = argument;
        this.creator = creator;
    }

    /** Accepts enum names, configuration names, and on-disk extensions. */
    @Nullable
    public static EnumRegionFileExtension fromString(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        for (EnumRegionFileExtension format : values()) {
            if (format.name.equals(normalized)
                    || format.argument.equals(normalized)
                    || format.name().toLowerCase(Locale.ROOT).equals(normalized)) {
                return format;
            }
        }
        if (normalized.equals("anvil")) {
            return MCA;
        }
        return null;
    }

    public IRegionCreateFunction getCreator() {
        return this.creator;
    }

    public String getArgument() {
        return this.argument;
    }

    public String getName() {
        return this.name;
    }
}
