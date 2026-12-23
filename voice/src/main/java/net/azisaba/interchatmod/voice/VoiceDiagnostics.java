package net.azisaba.interchatmod.voice;

import dev.onvoid.webrtc.RTCStatsReport;
import dev.onvoid.webrtc.e2ee.CryptoFailure;
import dev.onvoid.webrtc.e2ee.CryptoStats;
import dev.onvoid.webrtc.media.audio.AudioDeviceModuleBase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;

/** One peer lifetime. Only log selected metrics, never the raw RTC report or device IDs. */
final class VoiceDiagnostics {
    private static final Logger LOG = LoggerFactory.getLogger("InterChatMod");
    private record Sample(double energy, double duration) {}
    private final Map<String, Sample> previous = new HashMap<>();

    static void log(String message, Object... args) {
        // TODO: Change info to debug after diagnosing Windows headset audio.
        LOG.info("[InterChat Voice] " + message, args);
    }

    static void devices(AudioDeviceModuleBase module) {
        try {
            log("deviceMode=default inputCandidates={} outputCandidates={}",
                    module.getRecordingDevices().stream().map(d -> d.getName().replaceAll("\\p{Cntrl}", " ")).toList(),
                    module.getPlayoutDevices().stream().map(d -> d.getName().replaceAll("\\p{Cntrl}", " ")).toList());
        } catch (RuntimeException e) {
            log("Device enumeration unavailable ({})", e.getClass().getSimpleName());
        }
    }

    static String drops(CryptoStats stats) {
        StringBuilder result = new StringBuilder().append(stats.getDroppedFrames());
        for (CryptoFailure reason : CryptoFailure.values()) {
            long count = stats.getDroppedFrames(reason);
            if (count > 0) result.append(' ').append(reason).append('=').append(count);
        }
        return result.toString();
    }

    // Window RMS captures speech between polls. Missing or stalled samples aren't silence.
    String rms(String id, Map<String, Object> fields) {
        if (!(fields.get("totalAudioEnergy") instanceof Number energy)
                || !(fields.get("totalSamplesDuration") instanceof Number duration)) return "n/a";
        Sample now = new Sample(energy.doubleValue(), duration.doubleValue());
        Sample last = previous.put(id, now);
        if (last == null) last = new Sample(0, 0);
        double seconds = now.duration - last.duration;
        double delta = now.energy - last.energy;
        if (seconds <= 0 || delta < 0) return "n/a";
        return String.format(Locale.ROOT, "%.6f", Math.sqrt(delta / seconds));
    }

    synchronized void report(RTCStatsReport report) {
        StringJoiner summary = new StringJoiner(" ");
        for (var stat : report.getStats().values()) {
            var a = stat.getAttributes();
            switch (stat.getType()) {
                case MEDIA_SOURCE -> summary.add("micRms=" + rms(stat.getId(), a));
                case OUTBOUND_RTP -> summary.add("packetsSent=" + a.getOrDefault("packetsSent", "n/a"));
                case INBOUND_RTP -> summary.add("rx[mid=" + a.getOrDefault("mid", "?")
                        + " packetsReceived=" + a.getOrDefault("packetsReceived", "n/a")
                        + " lost=" + a.getOrDefault("packetsLost", "n/a")
                        + " concealedSamples=" + a.getOrDefault("concealedSamples", "n/a")
                        + " rxRms=" + rms(stat.getId(), a) + "]");
            }
        }
        log("RTC {}", summary.setEmptyValue("no audio stats"));
    }
}
