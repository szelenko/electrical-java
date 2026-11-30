package app.electrical.app;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.Properties;
import org.junit.jupiter.api.Test;

/** The version line source: cached, read from {@code version.properties}, empty when the resource is absent. */
class AppVersionTest {

    /** Loads the application classes again in a loader that does not see the version resource. */
    static final class WithoutVersionResource extends ClassLoader {

        WithoutVersionResource() {
            super(AppVersionTest.class.getClassLoader());
        }

        private static boolean hidden(String name) {
            return name.endsWith("version.properties");
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (!name.startsWith("app.electrical.app.")) {
                return super.loadClass(name, resolve);
            }
            synchronized (getClassLoadingLock(name)) {
                Class<?> loaded = findLoadedClass(name);
                if (loaded == null) {
                    try (InputStream in = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                        if (in == null) {
                            throw new ClassNotFoundException(name);
                        }
                        byte[] bytes = in.readAllBytes();
                        loaded = defineClass(name, bytes, 0, bytes.length);
                    } catch (IOException e) {
                        throw new ClassNotFoundException(name, e);
                    }
                }
                return loaded;
            }
        }

        @Override
        public java.net.URL getResource(String name) {
            return hidden(name) ? null : super.getResource(name);
        }

        @Override
        public InputStream getResourceAsStream(String name) {
            return hidden(name) ? null : super.getResourceAsStream(name);
        }
    }

    @Test
    void theVersionIsReadFromTheBuildResource() throws IOException {
        Properties expected = new Properties();
        try (InputStream in = AppVersion.class.getResourceAsStream("version.properties")) {
            assertThat(in).as("the build generates version.properties").isNotNull();
            expected.load(in);
        }

        AppVersion version = AppVersion.load();

        assertThat(version.version()).isEqualTo(expected.getProperty("version").trim()).isNotEmpty();
        assertThat(version.commit()).isEqualTo(expected.getProperty("commit", "").trim());
    }

    @Test
    void theVersionIsReadOnceAndCached() {
        assertThat(AppVersion.load()).isSameAs(AppVersion.load());
    }

    @Test
    void aMissingResourceGivesEmptyVersionAndCommit() throws Exception {
        Class<?> type = new WithoutVersionResource().loadClass(AppVersion.class.getName());
        Method load = type.getDeclaredMethod("load");
        load.setAccessible(true);
        Object version = load.invoke(null);

        Method versionText = type.getDeclaredMethod("version");
        Method commitText = type.getDeclaredMethod("commit");
        versionText.setAccessible(true);
        commitText.setAccessible(true);
        assertThat(versionText.invoke(version)).isEqualTo("");
        assertThat(commitText.invoke(version)).isEqualTo("");
    }
}
