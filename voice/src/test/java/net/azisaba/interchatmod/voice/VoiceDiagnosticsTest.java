package net.azisaba.interchatmod.voice;

import org.junit.Test;
import java.util.Map;
import static org.junit.Assert.assertEquals;

public class VoiceDiagnosticsTest {
    @Test
    public void separatesStreamsAndDistinguishesSilenceFromMissingSamples() {
        VoiceDiagnostics stats = new VoiceDiagnostics();
        assertEquals("n/a", stats.rms("mic", Map.of()));
        var first = Map.<String, Object>of("totalAudioEnergy", 0.25, "totalSamplesDuration", 1);
        assertEquals("0.500000", stats.rms("mic", first));
        assertEquals("0.500000", stats.rms("rx", first));
        assertEquals("n/a", stats.rms("mic", first));
        assertEquals("0.000000", stats.rms("mic", Map.of("totalAudioEnergy", 0.25, "totalSamplesDuration", 2)));
    }
}
