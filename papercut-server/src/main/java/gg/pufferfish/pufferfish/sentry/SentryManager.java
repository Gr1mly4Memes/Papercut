package gg.pufferfish.pufferfish.sentry;

import gg.pufferfish.pufferfish.PufferfishConfig;
import io.sentry.Sentry;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class SentryManager {
    private static final Logger logger = LogManager.getLogger(SentryManager.class);

    private static boolean initialized;
    private static PufferfishSentryAppender appender;

    private SentryManager() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }

        PufferfishSentryAppender newAppender = null;
        try {
            Sentry.init(options -> {
                options.setDsn(PufferfishConfig.sentryDsn);
                options.setMaxBreadcrumbs(100);
            });

            newAppender = new PufferfishSentryAppender();
            newAppender.start();
            rootLogger().addAppender(newAppender);
            appender = newAppender;
            initialized = true;
            logger.info("Sentry logging started!");
        } catch (Exception e) {
            if (newAppender != null) {
                rootLogger().removeAppender(newAppender);
                newAppender.stop();
            }
            appender = null;
            initialized = false;
            try {
                Sentry.close();
            } catch (Exception closeFailure) {
                logger.debug("Failed to close partially initialized Sentry SDK", closeFailure);
            }
            logger.warn("Failed to initialize sentry!", e);
        }
    }

    /** Detaches the appender and closes the SDK during server shutdown. */
    public static synchronized void shutdown() {
        if (appender != null) {
            rootLogger().removeAppender(appender);
            appender.stop();
            appender = null;
        }
        if (initialized) {
            try {
                Sentry.close();
            } catch (Exception e) {
                logger.warn("Failed to close Sentry cleanly", e);
            }
            initialized = false;
        }
    }

    private static org.apache.logging.log4j.core.Logger rootLogger() {
        return (org.apache.logging.log4j.core.Logger) LogManager.getRootLogger();
    }
}
