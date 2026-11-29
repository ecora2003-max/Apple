import com.reandroid.arsc.chunk.xml.ResXmlAttribute;
import com.reandroid.arsc.chunk.xml.ResXmlDocument;
import com.reandroid.arsc.chunk.xml.ResXmlElement;
import com.reandroid.arsc.value.ValueType;

import java.io.File;
import java.io.InputStream;
import java.util.Iterator;
import java.util.zip.ZipFile;

/** Adds the TV launcher entry and landscape orientation to the pinned merged manifest. */
class TvManifest {
    private static final int NAME = 0x01010003;
    private static final int REQUIRED = 0x0101028e;
    private static final int SCREEN_ORIENTATION = 0x0101001e;
    private static final String MAIN_ACTIVITY = "com.apple.android.music.common.MainActivity";
    private static final String MAIN_ACTION = "android.intent.action.MAIN";
    private static final String LAUNCHER = "android.intent.category.LAUNCHER";
    private static final String LEANBACK_LAUNCHER = "android.intent.category.LEANBACK_LAUNCHER";

    public static void main(String[] args) throws Exception {
        if (args.length != 2) {
            throw new IllegalArgumentException("Usage: TvManifest merged-apk output-manifest");
        }
        ResXmlDocument document = new ResXmlDocument();
        try (ZipFile apk = new ZipFile(args[0]);
             InputStream manifest = apk.getInputStream(apk.getEntry("AndroidManifest.xml"))) {
            document.readBytes(manifest);
        }

        ResXmlElement root = document.getDocumentElement();
        ResXmlElement application = root.getElement("application");
        ResXmlElement activity = namedChild(application, "activity", MAIN_ACTIVITY);
        if (activity == null) {
            throw new IllegalStateException("MainActivity not found");
        }
        ResXmlElement launcher = findLauncher(activity);
        if (namedChild(launcher, "category", LEANBACK_LAUNCHER) == null) {
            setName(launcher.newElement("category"), LEANBACK_LAUNCHER);
        }
        activity.getOrCreateAndroidAttribute("screenOrientation", SCREEN_ORIENTATION)
                .setTypeAndData(ValueType.DEC, 0);
        makeOptional(root, "android.software.leanback");
        makeOptional(root, "android.hardware.touchscreen");
        document.refresh();
        document.writeBytes(new File(args[1]));
    }

    private static ResXmlElement findLauncher(ResXmlElement activity) {
        ResXmlElement launcher = null;
        for (Iterator<ResXmlElement> filters = activity.getElements("intent-filter"); filters.hasNext(); ) {
            ResXmlElement filter = filters.next();
            if (namedChild(filter, "action", MAIN_ACTION) != null && namedChild(filter, "category", LAUNCHER) != null) {
                if (launcher != null) {
                    throw new IllegalStateException("Multiple MAIN/LAUNCHER filters on MainActivity");
                }
                launcher = filter;
            }
        }
        if (launcher == null) {
            throw new IllegalStateException("MainActivity has no MAIN/LAUNCHER filter");
        }
        return launcher;
    }

    private static void makeOptional(ResXmlElement root, String name) {
        ResXmlElement feature = namedChild(root, "uses-feature", name);
        if (feature == null) {
            feature = root.newElement("uses-feature");
            setName(feature, name);
        }
        feature.getOrCreateAndroidAttribute("required", REQUIRED).setValueAsBoolean(false);
    }

    private static void setName(ResXmlElement element, String value) {
        element.getOrCreateAndroidAttribute("name", NAME).setValueAsString(value);
    }

    private static ResXmlElement namedChild(ResXmlElement parent, String elementName, String value) {
        ResXmlElement match = null;
        for (Iterator<ResXmlElement> elements = parent.getElements(elementName); elements.hasNext(); ) {
            ResXmlElement element = elements.next();
            ResXmlAttribute name = element.searchAttributeByResourceId(NAME);
            if (name != null && value.equals(name.getValueAsString())) {
                if (match != null) {
                    throw new IllegalStateException("Unexpected duplicate manifest element for " + value);
                }
                match = element;
            }
        }
        return match;
    }
}
