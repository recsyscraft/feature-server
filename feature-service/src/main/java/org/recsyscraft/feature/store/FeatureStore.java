package org.recsyscraft.feature.store;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletionStage;

/** Storage boundary: ordered results, empty map means missing, failures are exceptional. */
public interface FeatureStore extends AutoCloseable {
    CompletionStage<List<Map<String, String>>> read(List<String> keys);

    @Override
    void close();
}
