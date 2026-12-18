package com.zoffcc.applications.trifa;

import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import static com.zoffcc.applications.trifa.TrifaToxService.battery_sleep_start_ms;
import static com.zoffcc.applications.trifa.TrifaToxService.stats_time_tox_not_iterating_ms;
import static com.zoffcc.applications.trifa.TrifaToxService.tox_startup_timestamp;

/** @noinspection ALL*/
public class NetProfiler extends AppCompatActivity
{

    // ---- named constants (extracted from inline magic numbers) ----
    private static final int VALUE_120 = 120;
    private static final int VALUE_1000 = 1000;
    private static final int VALUE_12 = 12;
    private static final int VALUE_30 = 30;
    private static final double VALUE_1000_0 = 1000.0;
    private static final double VALUE_86400000_0 = 86400000.0;
    private static final double VALUE_100_0 = 100.0;
    private static final int VALUE_4 = 4;
    private static final int VALUE_10 = 10;
    private static final int VALUE_5 = 5;
    private static final int VALUE_60 = 60;
    private static final int VALUE_24 = 24;
    private static final double VALUE_500_0 = 500.0;
    private static final double VALUE_1024_0 = 1024.0;
    private static final double VALUE_0_02 = 0.02;
    private static final double VALUE_3_000_000_000_0 = 3_000_000_000.0;
    private static final int VALUE_3600 = 3600;
    private static final float VALUE_0_05F = 0.05f;
    private static final double VALUE_3_0 = 3.0;
    private static final double VALUE_10_000_000_0 = 10_000_000.0;
    private static final float VALUE_0_25F = 0.25f;
    private static final float VALUE_0_5F = 0.5f;
    private static final float VALUE_0_75F = 0.75f;
    private static final int VALUE_180 = 180;
    private static final int VALUE_255 = 255;
    private static final int VALUE_200 = 200;
    private static final float VALUE_0_6F = 0.6f;


    // Exporter configuration
    private static final int REQ_EXPORT_TREE = 0x52;
    private static final String PREF_EXPORT_TREE_URI = "netprofiler_export_tree_uri";
    private DocumentExporter documentExporter;

    // UI Elements
    private TextView tvSentBytes, tvSentRate, tvSentPkts;
    private TextView tvSentTcp, tvSentUdp;
    private TextView tvRecvBytes, tvRecvRate, tvRecvPkts;
    private TextView tvRecvTcp, tvRecvUdp;
    private TextView tvUptimeValue;
    private TextView tvSleepValue;
    private TextView tvDeepSleepValue;
    private View viewSentHeat, viewRecvHeat, viewCpuHeat;
    private TextView tvSentHeatRate, tvRecvHeatRate, tvCpuHeatRate;
    private RecyclerView rvPackets;
    private TextView tvWakeupHistory;
    private TextView tvNetAvgValue;
    private TextView tvNet24hValue;

    private ViewGroup tv_os_deep_sleep_container;

    private PacketAdapter adapter;
    private final List<PacketStat> packetStats = new ArrayList<>();

    // Executor for background polling
    private ScheduledExecutorService executor;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    // Previous stats for rate calculation
    private long prevSentBytes = 0;
    private long prevRecvBytes = 0;
    private long prevMidBytes = 0;
    private long prevCpuCycles = 0;
    private final Map<String, Long> prevPacketBytes = new HashMap<>();
    private long prevTimestamp = System.currentTimeMillis();
    private boolean isFirstSample = true;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState)
    {
        on_create_setup_views(savedInstanceState);
        try
        {
            if (tvSleepValue.getParent() instanceof android.view.View)
            {
                ((android.view.View) tvSleepValue.getParent()).setOnClickListener(v -> showSleepLogDialog());
            }
        }
        catch(Exception e)
        {
        }

        rvPackets = findViewById(R.id.rv_packets);

        // Setup RecyclerView (Auto-fit columns based on screen width, min 120dp per box)
        int spanCount = getResources().getDisplayMetrics().widthPixels / dpToPx(VALUE_120);
        if (spanCount < 2)
        {
            spanCount = 2;
        }
        rvPackets.setLayoutManager(new GridLayoutManager(this, spanCount));
        adapter = new PacketAdapter(packetStats);
        rvPackets.setAdapter(adapter);
    }

    /** Part of onCreate(): finds the views and sets up the buttons. */
    private void on_create_setup_views(final Bundle savedInstanceState)
    {
        try
        {
            super.onCreate(savedInstanceState);
            setContentView(R.layout.activity_netprofiler);

            // Initialize the reusable exporter
            documentExporter = new DocumentExporter(this, PREF_EXPORT_TREE_URI, REQ_EXPORT_TREE);

            // Bind views
            tvSentBytes = findViewById(R.id.tv_sent_bytes);
            tvSentRate = findViewById(R.id.tv_sent_rate);
            tvSentPkts = findViewById(R.id.tv_sent_pkts);
            tvSentTcp = findViewById(R.id.tv_sent_tcp);
            tvSentUdp = findViewById(R.id.tv_sent_udp);

            tvRecvBytes = findViewById(R.id.tv_recv_bytes);
            tvRecvRate = findViewById(R.id.tv_recv_rate);
            tvRecvPkts = findViewById(R.id.tv_recv_pkts);
            tvRecvTcp = findViewById(R.id.tv_recv_tcp);
            tvRecvUdp = findViewById(R.id.tv_recv_udp);

            tvUptimeValue = findViewById(R.id.tv_uptime_value);
            tvSleepValue = findViewById(R.id.tv_sleep_value);
            tvDeepSleepValue = findViewById(R.id.tv_deepsleep_value);
            tvNetAvgValue = findViewById(R.id.tv_net_avg_value);
            tvNet24hValue = findViewById(R.id.tv_net_24h_value);

            viewSentHeat = findViewById(R.id.view_sent_heat);
            viewRecvHeat = findViewById(R.id.view_recv_heat);
            viewCpuHeat = findViewById(R.id.view_cpu_heat);

            tvSentHeatRate = findViewById(R.id.tv_sent_heat_rate);
            tvRecvHeatRate = findViewById(R.id.tv_recv_heat_rate);
            tvCpuHeatRate = findViewById(R.id.tv_cpu_heat_rate);

            tv_os_deep_sleep_container = findViewById(R.id.tv_os_deep_sleep_container);
            try
            {
                tv_os_deep_sleep_container.setOnClickListener(v ->
                {
                    Intent intent = new Intent(v.getContext(), HistoryChartActivity.class);
                    startActivity(intent);
                });
            }
            catch(Exception e)
            {
                e.printStackTrace();
            }

            tvWakeupHistory = findViewById(R.id.tv_wakeup_history);
            tvWakeupHistory.setOnClickListener(v -> showWakeupDetailsDialog());
            try
            {
                if (tvWakeupHistory.getParent() instanceof android.view.View)
                {
                    ((android.view.View) tvWakeupHistory.getParent()).setOnClickListener(v -> showWakeupDetailsDialog());
                }
            }
            catch(Exception e)
            {
            }

            tvSleepValue.setOnClickListener(v -> showSleepLogDialog());
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data)
    {
        super.onActivityResult(requestCode, resultCode, data);
        // Let the exporter handle the SAF result
        if (documentExporter != null)
        {
            documentExporter.handleActivityResult(requestCode, resultCode, data);
        }
    }

    @Override
    protected void onResume()
    {
        super.onResume();
        startPolling();
    }

    @Override
    protected void onPause()
    {
        super.onPause();
        stopPolling();
    }

    private void startPolling()
    {
        if (executor == null || executor.isShutdown())
        {
            executor = Executors.newSingleThreadScheduledExecutor();
            executor.scheduleWithFixedDelay(this::pollNetworkStats, 0, VALUE_1000, TimeUnit.MILLISECONDS);
        }
    }

    private void stopPolling()
    {
        if (executor != null)
        {
            executor.shutdownNow();
            executor = null;
        }
    }

    private String getTimestamp()
    {
        return new java.text.SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new java.util.Date());
    }

    private void exportTextFile(String fileName, String content)
    {
        documentExporter.ensureDirectory(() ->
        {
            new Thread(() ->
            {
                try
                {
                    Uri fileUri = documentExporter.createFileUri(fileName, "text/plain");
                    if (fileUri == null)
                    {
                        runOnUiThread(() -> Toast.makeText(this, R.string.export_failed_no_file, Toast.LENGTH_SHORT).show());
                        return;
                    }
                    try (OutputStream os = getContentResolver().openOutputStream(fileUri, "w"))
                    {
                        if (os == null)
                        {
                            runOnUiThread(() -> Toast.makeText(this, R.string.export_failed_no_stream, Toast.LENGTH_SHORT).show());
                            return;
                        }
                        os.write(content.getBytes(StandardCharsets.UTF_8));
                        os.flush();
                    }
                    runOnUiThread(() -> Toast.makeText(this, getString(R.string.export_saved) + " " + fileName, Toast.LENGTH_SHORT).show());
                }
                catch (Exception e)
                {
                    runOnUiThread(() -> Toast.makeText(this, getString(R.string.export_failed) + " " + e.getMessage(), Toast.LENGTH_SHORT).show());
                }
            }, "netprofiler-export").start();
        }, error -> runOnUiThread(() -> Toast.makeText(this, error, Toast.LENGTH_SHORT).show()));
    }

    private void showSleepLogDialog()
    {
        // Fetch the dump from HelperGeneric
        String logDump = HelperGeneric.battery_sleep_log_dump();
        boolean hasData = logDump != null && !logDump.trim().isEmpty();

        // Create a ScrollView and TextView for the dialog content
        android.widget.ScrollView scrollView = new android.widget.ScrollView(this);
        android.widget.TextView textView = new android.widget.TextView(this);

        textView.setText(hasData ? logDump : getString(R.string.netprof_no_log_entries));
        textView.setTypeface(android.graphics.Typeface.MONOSPACE);
        textView.setTextSize(VALUE_12); // Smaller text for better log readability
        textView.setPadding(VALUE_30, VALUE_30, VALUE_30, VALUE_30);
        textView.setTextIsSelectable(true); // Allow user to long-press and copy text

        scrollView.addView(textView);

        // Build and show the dialog
        androidx.appcompat.app.AlertDialog.Builder builder = new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(R.string.netprof_sleep_log_title)
                .setView(scrollView)
                .setPositiveButton(R.string.info_close, null);

        if (hasData)
        {
            builder.setNeutralButton(R.string.netprof_export_log, (dialog, which) ->
            {
                String fileName = "tox_sleep_log_" + getTimestamp() + ".txt";
                exportTextFile(fileName, logDump);
            });
        }

        builder.show();
    }

    private void pollNetworkStats()
    {
        if (tox_startup_timestamp == -1L)
        {
            return;
        }

        long currentTime = System.currentTimeMillis();
        double deltaTimeSec = (currentTime - prevTimestamp) / VALUE_1000_0;

        int typeTcp = ToxVars.TOX_NETPROF_PACKET_TYPE.TOX_NETPROF_PACKET_TYPE_TCP.value;
        int typeUdp = ToxVars.TOX_NETPROF_PACKET_TYPE.TOX_NETPROF_PACKET_TYPE_UDP.value;
        int dirSent = ToxVars.TOX_NETPROF_DIRECTION.TOX_NETPROF_DIRECTION_SENT.value;
        int dirRecv = ToxVars.TOX_NETPROF_DIRECTION.TOX_NETPROF_DIRECTION_RECV.value;

        long tcpSentCount = MainActivity.tox_netprof_get_packet_total_count(typeTcp, dirSent);
        long tcpRecvCount = MainActivity.tox_netprof_get_packet_total_count(typeTcp, dirRecv);
        long udpSentCount = MainActivity.tox_netprof_get_packet_total_count(typeUdp, dirSent);
        long udpRecvCount = MainActivity.tox_netprof_get_packet_total_count(typeUdp, dirRecv);

        long tcpSentBytes = MainActivity.tox_netprof_get_packet_total_bytes(typeTcp, dirSent);
        long tcpRecvBytes = MainActivity.tox_netprof_get_packet_total_bytes(typeTcp, dirRecv);
        add_middleware_stats(currentTime, deltaTimeSec, typeTcp, typeUdp, dirSent, dirRecv, tcpSentCount, tcpRecvCount, udpSentCount, udpRecvCount, tcpSentBytes, tcpRecvBytes);
    }

    /** Part of pollNetworkStats(): adds the middleware stats and saves the previous values. */
    private void add_middleware_stats(final long currentTime, final double deltaTimeSec, final int typeTcp, final int typeUdp, final int dirSent, final int dirRecv, final long tcpSentCount, final long tcpRecvCount, final long udpSentCount, final long udpRecvCount, final long tcpSentBytes, final long tcpRecvBytes)
    {
        try
        {
            long udpSentBytes = MainActivity.tox_netprof_get_packet_total_bytes(typeUdp, dirSent);
            long udpRecvBytes = MainActivity.tox_netprof_get_packet_total_bytes(typeUdp, dirRecv);

            long totalSentCount = tcpSentCount + udpSentCount;
            long totalRecvCount = tcpRecvCount + udpRecvCount;
            long totalSentBytes = tcpSentBytes + udpSentBytes;
            long totalRecvBytes = tcpRecvBytes + udpRecvBytes;

            long[] midStats = MainActivity.tox_group_mid_get_network_stats();
            long midSentBytes = (midStats != null && midStats.length > 0) ? midStats[0] : 0;
            long midRecvBytes = (midStats != null && midStats.length > 1) ? midStats[1] : 0;
            long midTotalBytes = midSentBytes + midRecvBytes;

            long cpuCyclesRaw = MainActivity.tox_get_estimated_cpu_cycles();
            long cpuCycles = Math.max(cpuCyclesRaw, 0);

            long sentBps = calculateRate(totalSentBytes, prevSentBytes, deltaTimeSec);
            long recvBps = calculateRate(totalRecvBytes, prevRecvBytes, deltaTimeSec);
            long midBps = calculateRate(midTotalBytes, prevMidBytes, deltaTimeSec);
            long cpuCyclesPerSec = calculateRate(cpuCycles, prevCpuCycles, deltaTimeSec);

            List<PacketStat> newStats = new ArrayList<>();

            // Add Middleware stat as a special entry at the top
            PacketStat midStat = new PacketStat();
            midStat.id = -1;
            midStat.name = "MIDDLEWARE";
            midStat.transport = "NGC";
            midStat.sentBytes = midSentBytes;
            midStat.recvBytes = midRecvBytes;
            midStat.bytesPerSec = midBps;
            newStats.add(midStat);

            for (ToxVars.TOX_NETPROF_PACKET_ID id : ToxVars.TOX_NETPROF_PACKET_ID.values())
            {
                addPacketStat(newStats, id, "TCP", typeTcp, dirSent, dirRecv, deltaTimeSec);
                addPacketStat(newStats, id, "UDP", typeUdp, dirSent, dirRecv, deltaTimeSec);
            }

            // Update previous stats
            prevSentBytes = totalSentBytes;
            prevRecvBytes = totalRecvBytes;
            prevMidBytes = midTotalBytes;
            prevCpuCycles = cpuCycles;
            prevTimestamp = currentTime;
            isFirstSample = false;

            // Post to UI thread
            final long fTotalSentBytes = totalSentBytes;
            final long fTotalRecvBytes = totalRecvBytes;
            final long fTotalSentCount = totalSentCount;
            final long fTotalRecvCount = totalRecvCount;
            final long fSentBps = sentBps;
            final long fRecvBps = recvBps;
            final long fCpuCps = cpuCyclesPerSec;
            final long fTcpSentBytes = tcpSentBytes;
            final long fUdpSentBytes = udpSentBytes;
            final long fTcpRecvBytes = tcpRecvBytes;
            final long fUdpRecvBytes = udpRecvBytes;

            mainHandler.post(() ->
            {
                updateSummaryCards(fTotalSentBytes, fTotalSentCount, fSentBps, fTotalRecvBytes, fTotalRecvCount, fRecvBps,
                                   fTcpSentBytes, fUdpSentBytes, fTcpRecvBytes, fUdpRecvBytes);
                updateHeatBars(fSentBps, fRecvBps, fCpuCps);

                packetStats.clear();
                packetStats.addAll(newStats);
                adapter.notifyDataSetChanged();
            });
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private void addPacketStat(List<PacketStat> list, ToxVars.TOX_NETPROF_PACKET_ID id, String transport, int type, int dirSent, int dirRecv, double deltaTimeSec)
    {
        long sC = MainActivity.tox_netprof_get_packet_id_count(type, id.value, dirSent);
        long rC = MainActivity.tox_netprof_get_packet_id_count(type, id.value, dirRecv);
        long sB = MainActivity.tox_netprof_get_packet_id_bytes(type, id.value, dirSent);
        long rB = MainActivity.tox_netprof_get_packet_id_bytes(type, id.value, dirRecv);
        long totalBytesNow = sB + rB;

        String key = id.name() + "@" + transport;
        long prevB = prevPacketBytes.containsKey(key) ? prevPacketBytes.get(key) : 0L;
        long bps = calculateRate(totalBytesNow, prevB, deltaTimeSec);
        prevPacketBytes.put(key, totalBytesNow);

        PacketStat stat = new PacketStat();
        stat.id = id.value;
        stat.name = id.name().replace("TOX_NETPROF_PACKET_ID_", "");
        stat.transport = transport;
        stat.sentCount = sC;
        stat.recvCount = rC;
        stat.sentBytes = sB;
        stat.recvBytes = rB;
        stat.bytesPerSec = bps;

        list.add(stat);
    }

    private long calculateRate(long currentBytes, long previousBytes, double deltaTimeSec)
    {
        if (isFirstSample || deltaTimeSec <= 0.0)
        {
            return 0;
        }
        long delta = currentBytes - previousBytes;
        if (delta < 0)
        {
            delta = 0;
        } // Handle counter wrap-around gracefully
        return (long) (delta / deltaTimeSec);
    }

    private void updateSummaryCards(long sentBytes, long sentPkts, long sentBps, long recvBytes, long recvPkts, long recvBps,
                                    long tcpSentBytes, long udpSentBytes, long tcpRecvBytes, long udpRecvBytes)
                                    {
        tvSentBytes.setText(formatBytes(sentBytes));
        tvSentRate.setText(formatRate(sentBps));
        tvSentPkts.setText(sentPkts + " pkts");
        tvSentTcp.setText("TCP: " + formatBytes(tcpSentBytes));
        tvSentUdp.setText("UDP: " + formatBytes(udpSentBytes));

        tvRecvBytes.setText(formatBytes(recvBytes));
        tvRecvRate.setText(formatRate(recvBps));
        tvRecvPkts.setText(recvPkts + " pkts");
        tvRecvTcp.setText("TCP: " + formatBytes(tcpRecvBytes));
        tvRecvUdp.setText("UDP: " + formatBytes(udpRecvBytes));

        long uptimeMillis = System.currentTimeMillis() - tox_startup_timestamp;
        tvUptimeValue.setText(formatUptime(uptimeMillis));

        // Calculate Network Averages & 24h Estimate ---
        double uptimeSec = uptimeMillis / VALUE_1000_0;
        long avgSentBps = 0;
        long avgRecvBps = 0;
        long total24hBytes = 0;

        if (uptimeSec > 0)
        {
            avgSentBps = (long) (sentBytes / uptimeSec);
            avgRecvBps = (long) (recvBytes / uptimeSec);

            long totalNetBytes = sentBytes + recvBytes;
            // (total bytes / ms since start) * ms in 24 hours (86400000)
            total24hBytes = (long) ((double) totalNetBytes / uptimeMillis * VALUE_86400000_0);
        }

        // formatRate handles B/s -> KB/s -> MB/s -> GB/s automatically
        tvNetAvgValue.setText("send: " + formatRate(avgSentBps) + "\nrecv: " + formatRate(avgRecvBps));

        // formatBytes handles B -> KB -> MB -> GB automatically
        tvNet24hValue.setText("24hrs: " + formatBytes(total24hBytes));
        // -------------------------------------------------------

        long currently_sleeping_ms = 0;
        if (battery_sleep_start_ms > 0)
        {
            currently_sleeping_ms = System.currentTimeMillis() - battery_sleep_start_ms;
        }
        long totalSleepMs = stats_time_tox_not_iterating_ms + currently_sleeping_ms;

        // Use the new formatter that always shows seconds and includes the percentage
        tvSleepValue.setText(formatSleepWithPercent(totalSleepMs, uptimeMillis));

        // --- DEEP SLEEP CALCULATION (cpuspy logic) ---
        // elapsedRealtime() includes deep sleep. uptimeMillis() does not.
        // The difference is the exact amount of time the CPU has been suspended since device boot.
        long currentElapsed = SystemClock.elapsedRealtime();
        long currentUptime = SystemClock.uptimeMillis();

        long totalDeepSleepMs = currentElapsed - currentUptime;
        long totalBootMs = currentElapsed;

        double sleepPct = (totalBootMs > 0) ? (totalDeepSleepMs * VALUE_100_0) / totalBootMs : 0.0;
        String humanDeepSleep = formatDuration(totalDeepSleepMs);

        tvDeepSleepValue.setText(humanDeepSleep + " (" + String.format(Locale.US, "%.1f%%", sleepPct) + ")");

        updateWakeupHistory();
    }

    /** Compact one-line view: specific emoji codes + relative age. */
    private void updateWakeupHistory()
    {
        long now = System.currentTimeMillis();
        StringBuilder sb = new StringBuilder();
        int idx = TrifaToxService.wakeup_ring_index;
        int maxHistory = TrifaToxService.MAX_WAKEUP_HISTORY;
        boolean hasHistory = false;

        for (int i = 0; i < maxHistory; i++)
        {
            int readIdx = (idx - 1 - i + maxHistory) % maxHistory;
            String reason = TrifaToxService.last_wakeup_reasons[readIdx];
            long time = TrifaToxService.last_wakeup_times[readIdx];
            long sleepDur = TrifaToxService.last_sleep_durations[readIdx];
            long awakeDur = TrifaToxService.last_awake_durations[readIdx];

            if (!(reason != null && time > 0))
            {
                continue;
            }
            if (hasHistory)
            {
                sb.append("\n");
            }

            String code = wakeupCode(reason);
            String ago = formatTimeAgo(now - time);

            // Format: 🔔push(2m ago) 💤20m ⚡5m
            sb.append(code).append("(").append(ago).append(" ago)");
            if (sleepDur > 0)
            {
                sb.append(" 💤").append(formatDurationShort(sleepDur));
            }
            if (awakeDur > 0)
            {
                sb.append(" ⚡").append(formatDurationShort(awakeDur));
            }

            hasHistory = true;

        }

        tvWakeupHistory.setText(hasHistory ? sb.toString() : getString(R.string.netprof_no_wakeups));
    }

    /** Compact but specific code for the one-line view. */
    private String wakeupCode(String reason)
    {
        if (reason == null || reason.isEmpty())
        {
            return "?";
        }

        if (reason.startsWith("INT:"))
        {
            String exc = reason.substring(VALUE_4);
            int colon = exc.indexOf(':');
            if (colon > 0)
            {
                exc = exc.substring(0, colon);
            }
            if (exc.length() > VALUE_10)
            {
                exc = exc.substring(0, VALUE_10);
            }
            return "⚠️" + exc;
        }
        if (reason.startsWith("PUSH_NTFY"))
        {
            return "🔔push";
        }
        if (reason.startsWith("PUSH_"))
        {
            return "🔔" + reason.substring(VALUE_5).toLowerCase(Locale.US);
        }

        switch (reason)
        {
            case "SCHED_FULL":   return "⏰full";
            case "UI_MSGVIEW":   return "📱msgV";
            case "UI_GROUPVIEW": return "📱grpV";
            case "MSG_IN":       return "💬msg";
            case "MSG_V2_IN":    return "💬msgv2";
            case "MSG_V3_IN":    return "💬msgv3";
            case "CALL_IN":      return "📞call";
            case "FT_IN":        return "📁ft";
            case "GC_INVITE":    return "👥ginv";
            case "CONF_INVITE":  return "👥cinv";
            case "ALARM":        return "⏰alarm";
            case "CALL_ACTIVE":     return "📞call";
            case "AUDIO_GROUP":     return "🔊agrpa";
            case "NGC_AUDIO_GROUP": return "🔊ngca";
            case "RECENT_ACTIVITY": return "✋actvy";
            case "RECENTLY_ONLINE": return "🟢onln";
            case "ONLINE_TS_UNSET": return "❓onTs";
            case "TRIG_EARLY": return "early";
            case "TRIG_UNKNOWN": return "❓trig";
            default:
                String r = reason.toLowerCase(Locale.US);
                if (r.length() > VALUE_12)
                {
                    r = r.substring(0, VALUE_12);
                }
                return r;
        }
    }

    /** Tap target: exact reasons with exact wall-clock timestamps. */
    private void showWakeupDetailsDialog()
    {
        long now = System.currentTimeMillis();
        StringBuilder sb = new StringBuilder();
        int idx = TrifaToxService.wakeup_ring_index;
        int maxHistory = TrifaToxService.MAX_WAKEUP_HISTORY;
        boolean hasHistory = false;

        for (int i = 0; i < maxHistory; i++)
        {
            int readIdx = (idx - 1 - i + maxHistory) % maxHistory;
            String reason = TrifaToxService.last_wakeup_reasons[readIdx];
            long time = TrifaToxService.last_wakeup_times[readIdx];
            long sleepDur = TrifaToxService.last_sleep_durations[readIdx];
            long awakeDur = TrifaToxService.last_awake_durations[readIdx];

            if (!(reason != null && time > 0))
            {
                continue;
            }
            String ts = new java.text.SimpleDateFormat("HH:mm:ss", Locale.US).format(new java.util.Date(time));

            sb.append("⏰ ").append(ts).append("  (").append(formatTimeAgo(now - time)).append(" ago)\n");
            sb.append("   Reason: ").append(reason).append("\n");
            if (sleepDur > 0)
            {
                sb.append("   💤 Sleep duration: ").append(formatDuration(sleepDur)).append("\n");
            }
            if (awakeDur > 0)
            {
                sb.append("   ⚡ Awake before sleep: ").append(formatDuration(awakeDur)).append("\n");
            }
            sb.append("\n");
            hasHistory = true;

        }

        androidx.appcompat.app.AlertDialog.Builder builder = new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(R.string.netprof_wake_history_title)
                .setPositiveButton(android.R.string.ok, null);

        if (hasHistory)
        {
            builder.setMessage(sb.toString());
            builder.setNeutralButton(R.string.netprof_export_log, (dialog, which) ->
            {
                String fileName = "tox_wakeup_history_" + getTimestamp() + ".txt";
                exportTextFile(fileName, sb.toString());
            });
        }
        else
        {
            builder.setMessage(R.string.netprof_no_wakeups_recorded);
        }

        builder.show();
    }

    private String formatDurationShort(long ms)
    {
        if (ms < 0)
        {
            ms = 0;
        }
        long sec = ms / VALUE_1000;
        if (sec < VALUE_60)
        {
            return sec + "s";
        }
        long min = sec / VALUE_60;
        if (min < VALUE_60)
        {
            return min + "m";
        }
        long hr = min / VALUE_60;
        if (hr < VALUE_24)
        {
            return hr + "h " + (min % VALUE_60) + "m";
        }
        long days = hr / VALUE_24;
        return days + "d " + (hr % VALUE_24) + "h";
    }

    private String formatTimeAgo(long ms)
    {
        if (ms < 0)
        {
            ms = 0;
        }
        long sec = ms / VALUE_1000;
        if (sec < VALUE_60)
        {
            return sec + "s";
        }
        long min = sec / VALUE_60;
        if (min < VALUE_60)
        {
            return min + "m";
        }
        long hr = min / VALUE_60;
        if (hr < VALUE_24)
        {
            return hr + "h";
        }
        long days = hr / VALUE_24;
        return days + "d";
    }

    /**
     * Formats milliseconds into a human-readable duration string that ALWAYS includes seconds,
     * and appends the percentage relative to the total uptime.
     * Example output: "02h 15m 30s (45.2%)"
     */
    private String formatSleepWithPercent(long sleepMs, long uptimeMs)
    {
        if (sleepMs < 0)
        {
            sleepMs = 0;
        }
        long seconds = sleepMs / VALUE_1000;
        long minutes = seconds / VALUE_60;
        long hours = minutes / VALUE_60;
        long days = hours / VALUE_24;

        seconds = seconds % VALUE_60;
        minutes = minutes % VALUE_60;
        hours = hours % VALUE_24;

        String timeStr;
        if (days > 0)
        {
            timeStr = String.format(Locale.US, "%dd %02dh %02dm %02ds", days, hours, minutes, seconds);
        }
        else if (hours > 0)
        {
            timeStr = String.format(Locale.US, "%02dh %02dm %02ds", hours, minutes, seconds);
        }
        else if (minutes > 0)
        {
            timeStr = String.format(Locale.US, "%02dm %02ds", minutes, seconds);
        }
        else
        {
            timeStr = String.format(Locale.US, "%02ds", seconds);
        }

        double pct = (uptimeMs > 0) ? (sleepMs * VALUE_100_0) / uptimeMs : 0.0;
        return timeStr + " (" + String.format(Locale.US, "%.1f%%", pct) + ")";
    }

    private void updateHeatBars(long sentBps, long recvBps, long cpuCps)
    {
        float sentRatio = rateToHeatRatio(sentBps);
        float recvRatio = rateToHeatRatio(recvBps);
        float cpuRatio = cpuToHeatRatio(cpuCps);

        int sentColor = getHeatColor(sentRatio);
        int recvColor = getHeatColor(recvRatio);
        int cpuColor = getHeatColor(cpuRatio);

        // Linear width based on 500KB/s max for network
        double maxBpsLinear = VALUE_500_0 * VALUE_1024_0;
        float sentWidthRatio = (float) Math.min(Math.max(sentBps / maxBpsLinear, VALUE_0_02), 1.0);
        float recvWidthRatio = (float) Math.min(Math.max(recvBps / maxBpsLinear, VALUE_0_02), 1.0);
        if (sentBps == 0)
        {
            sentWidthRatio = 0;
        }
        if (recvBps == 0)
        {
            recvWidthRatio = 0;
        }

        // Linear width based on 3 Gc/s max for CPU
        double maxCpsLinear = VALUE_3_000_000_000_0;
        float cpuWidthRatio = (float) Math.min(Math.max(cpuCps / maxCpsLinear, VALUE_0_02), 1.0);
        if (cpuCps == 0)
        {
            cpuWidthRatio = 0;
        }

        viewSentHeat.setBackgroundColor(sentColor);
        viewRecvHeat.setBackgroundColor(recvColor);
        viewCpuHeat.setBackgroundColor(cpuColor);

        viewSentHeat.setPivotX(0);
        viewSentHeat.setScaleX(sentWidthRatio);

        viewRecvHeat.setPivotX(0);
        viewRecvHeat.setScaleX(recvWidthRatio);

        viewCpuHeat.setPivotX(0);
        viewCpuHeat.setScaleX(cpuWidthRatio);

        tvSentHeatRate.setText(formatRate(sentBps));
        tvRecvHeatRate.setText(formatRate(recvBps));
        tvCpuHeatRate.setText(formatCycles(cpuCps));
    }

    /**
     * Shows a detailed popup dialog for a specific packet or the middleware box.
     */
    public static void showPacketDetailsDialog(android.content.Context context, PacketStat stat)
    {
        StringBuilder sb = new StringBuilder();
        String title;

        if (stat.id == -1)
        {
            // Middleware details
            title = "Middleware Details";
            sb.append("Middleware Custom Packets (NGC)\n");
            sb.append("\n");
            sb.append("Sent: ").append(formatBytes(stat.sentBytes)).append("\n");
            sb.append("Recv: ").append(formatBytes(stat.recvBytes)).append("\n");
            sb.append("Rate: ").append(formatRate(stat.bytesPerSec)).append("\n");
            sb.append("\n");
            sb.append("Total: ").append(formatBytes(stat.sentBytes + stat.recvBytes)).append("\n");
        }
        else
        {
            // Standard Packet Details
            String hexId = String.format(Locale.US, "0x%02X", stat.id);
            title = stat.name + " (" + stat.transport + ")";

            sb.append("Transport: ").append(stat.transport).append("\n");
            sb.append("Packet ID: ").append(hexId).append(" (").append(stat.id).append(")\n");
            sb.append("\n");
            sb.append("Sent: ").append(stat.sentCount).append(" pkts (").append(formatBytes(stat.sentBytes)).append(")\n");
            sb.append("Recv: ").append(stat.recvCount).append(" pkts (").append(formatBytes(stat.recvBytes)).append(")\n");
            sb.append("Rate: ").append(formatRate(stat.bytesPerSec)).append("\n");
            sb.append("\n");
            long totalBytes = stat.sentBytes + stat.recvBytes;
            long totalPkts = stat.sentCount + stat.recvCount;
            sb.append("Total: ").append(totalPkts).append(" pkts (").append(formatBytes(totalBytes)).append(")\n");
        }

        new androidx.appcompat.app.AlertDialog.Builder(context)
                .setTitle(title)
                .setMessage(sb.toString())
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    // --- Formatting & Math Helpers ---

    /** Human readable size, see UiFormat.format_bytes_for_ui(). */
    public static String formatBytes(long bytes)
    {
        return UiFormat.format_bytes_for_ui(bytes);
    }

    /** Human readable speed, see UiFormat.format_bytes_per_second_for_ui(). */
    public static String formatRate(long bytesPerSec)
    {
        return UiFormat.format_bytes_per_second_for_ui(bytesPerSec);
    }

    public static String formatCycles(long cps)
    {
        if (cps <= 0)
        {
            return "0 c/s";
        }
        if (cps < VALUE_1000)
        {
            return cps + " c/s";
        }
        double k = cps / VALUE_1000_0;
        if (k < VALUE_1000)
        {
            return String.format(Locale.US, "%.1f Kc/s", k);
        }
        double m = k / VALUE_1000_0;
        if (m < VALUE_1000)
        {
            return String.format(Locale.US, "%.1f Mc/s", m);
        }
        double g = m / VALUE_1000_0;
        return String.format(Locale.US, "%.2f Gc/s", g);
    }

    public static String formatUptime(long millis)
    {
        if (millis < 0)
        {
            return "00:00:00";
        }
        long totalSeconds = millis / VALUE_1000;
        long hours = totalSeconds / VALUE_3600;
        long minutes = (totalSeconds % VALUE_3600) / VALUE_60;
        long seconds = totalSeconds % VALUE_60;
        return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds);
    }

    /**
     * Formats milliseconds into a human-readable duration string (e.g., "1d 02h 30m 15s").
     */
    private String formatDuration(long ms)
    {
        if (ms < 0)
        {
            ms = 0;
        }
        long seconds = ms / VALUE_1000;
        long minutes = seconds / VALUE_60;
        long hours = minutes / VALUE_60;
        long days = hours / VALUE_24;

        seconds = seconds % VALUE_60;
        minutes = minutes % VALUE_60;
        hours = hours % VALUE_24;

        if (days > 0)
        {
            return String.format(Locale.US, "%dd %02dh", days, hours);
        }
        else if (hours > 0)
        {
            return String.format(Locale.US, "%02dh %02dm", hours, minutes);
        }
        else if (minutes > 0)
        {
            return String.format(Locale.US, "%02dm %02ds", minutes, seconds);
        }
        else
        {
            return String.format(Locale.US, "%02ds", seconds);
        }
    }

    public static float rateToHeatRatio(long bytesPerSec)
    {
        if (bytesPerSec <= 0)
        {
            return 0f;
        }
        double maxBps = VALUE_500_0 * VALUE_1024_0;
        double logMax = Math.log10(maxBps);
        double logVal = Math.log10(Math.max(bytesPerSec, 1.0));
        float ratio = (float) Math.min(Math.max(logVal / logMax, 0.0), 1.0);
        return Math.max(ratio, VALUE_0_05F);
    }

    /**
     * Map CPU cycles per second to a 0..1 heat ratio.
     * Uses a shifted log scale from 10 Mc/s to 10 Gc/s.
     */
    public static float cpuToHeatRatio(long cps)
    {
        if (cps <= 10_000_000L)
        {
            return 0f;
        } // Below 10 Mc/s is essentially idle
        double logMax = VALUE_3_0; // 10 Mc/s to 10 Gc/s is 3 decades
        double logVal = Math.log10(cps / VALUE_10_000_000_0);
        float ratio = (float) Math.min(Math.max(logVal / logMax, 0.0), 1.0);
        return Math.max(ratio, VALUE_0_05F);
    }

    public static int lerpColor(int c1, int c2, float t)
    {
        float f = Math.min(Math.max(t, 0f), 1f);
        int a = (int) (Color.alpha(c1) + (Color.alpha(c2) - Color.alpha(c1)) * f);
        int r = (int) (Color.red(c1) + (Color.red(c2) - Color.red(c1)) * f);
        int g = (int) (Color.green(c1) + (Color.green(c2) - Color.green(c1)) * f);
        int b = (int) (Color.blue(c1) + (Color.blue(c2) - Color.blue(c1)) * f);
        return Color.argb(a, r, g, b);
    }

    public static int getHeatColor(float ratio)
    {
        float r = Math.min(Math.max(ratio, 0f), 1f);
        int C_NONE = Color.parseColor("#2C2C2E");
        int C_LOW1 = Color.parseColor("#1A237E");
        int C_LOW2 = Color.parseColor("#0288D1");
        int C_MED  = Color.parseColor("#4CAF50");
        int C_HIGH = Color.parseColor("#FFEB3B");
        int C_MAX  = Color.parseColor("#F44336");

        if (r == 0f)
        {
            return C_NONE;
        }
        if (r < VALUE_0_25F)
        {
            return lerpColor(C_LOW1, C_LOW2, r / VALUE_0_25F);
        }
        if (r < VALUE_0_5F)
        {
            return lerpColor(C_LOW2, C_MED, (r - VALUE_0_25F) / VALUE_0_25F);
        }
        if (r < VALUE_0_75F)
        {
            return lerpColor(C_MED, C_HIGH, (r - VALUE_0_5F) / VALUE_0_25F);
        }
        return lerpColor(C_HIGH, C_MAX, (r - VALUE_0_75F) / VALUE_0_25F);










    }

    private int dpToPx(int dp)
    {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }

    // --- Data Model & Adapter ---

    private static class PacketStat
    {
        int id;
        String name;
        String transport;
        long sentCount;
        long recvCount;
        long sentBytes;
        long recvBytes;
        long bytesPerSec;
    }

    private static class PacketAdapter extends RecyclerView.Adapter<PacketAdapter.ViewHolder>
    {
        private final List<PacketStat> stats;

        public PacketAdapter(List<PacketStat> stats)
        {
            this.stats = stats;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType)
        {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_netprof_packet, parent, false);
            return new ViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position)
        {
            PacketStat stat = stats.get(position);
            holder.bind(stat);
            holder.itemView.setOnClickListener(v -> showPacketDetailsDialog(v.getContext(), stat));
        }

        @Override
        public int getItemCount()
        {
            return stats.size();
        }

        static class ViewHolder extends RecyclerView.ViewHolder
        {
            LinearLayout layoutPacket;
            TextView tvName, tvTransport, tvBytes, tvRatePkts;

            public ViewHolder(@NonNull View itemView)
            {
                super(itemView);
                layoutPacket = itemView.findViewById(R.id.layout_packet);
                tvName = itemView.findViewById(R.id.tv_packet_name);
                tvTransport = itemView.findViewById(R.id.tv_packet_transport);
                tvBytes = itemView.findViewById(R.id.tv_packet_bytes);
                tvRatePkts = itemView.findViewById(R.id.tv_packet_rate_pkts);
            }

            public void bind(PacketStat stat)
            {
                if (stat.id == -1)
                {
                    // Middleware
                    tvName.setText("MIDDLEWARE");
                    tvTransport.setText("NGC");
                    tvBytes.setText(formatBytes(stat.sentBytes + stat.recvBytes));
                    tvRatePkts.setText("S: " + formatBytes(stat.sentBytes) + "\n" + "R: " + formatBytes(stat.recvBytes));
                    layoutPacket.setBackgroundColor(Color.parseColor("#9C27B0"));
                    tvName.setTextColor(Color.WHITE);
                    tvTransport.setTextColor(Color.argb(VALUE_180, VALUE_255, VALUE_255, VALUE_255));
                    tvBytes.setTextColor(Color.WHITE);
                    tvRatePkts.setTextColor(Color.argb(VALUE_200, VALUE_255, VALUE_255, VALUE_255));
                }
                else
                {
                    tvName.setText(stat.name);
                    tvTransport.setText(stat.transport);
                    long totalBytes = stat.sentBytes + stat.recvBytes;
                    long totalPkts = stat.sentCount + stat.recvCount;
                    tvBytes.setText(formatBytes(totalBytes));
                    tvRatePkts.setText(formatRate(stat.bytesPerSec) + "\n" + totalPkts + " pkts");

                    float heatRatio = rateToHeatRatio(stat.bytesPerSec);
                    int bgColor = getHeatColor(heatRatio);
                    layoutPacket.setBackgroundColor(bgColor);

                    int textColor = heatRatio > VALUE_0_6F ? Color.BLACK : Color.WHITE;
                    int subTextColor = heatRatio > VALUE_0_6F ? Color.argb(VALUE_200, 0, 0, 0) : Color.argb(VALUE_200, VALUE_255, VALUE_255, VALUE_255);

                    tvName.setTextColor(textColor);
                    tvTransport.setTextColor(subTextColor);
                    tvBytes.setTextColor(textColor);
                    tvRatePkts.setTextColor(subTextColor);
                }
            }
        }
    }
}
