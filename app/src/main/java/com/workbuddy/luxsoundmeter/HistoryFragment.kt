package com.workbuddy.luxsoundmeter

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.workbuddy.luxsoundmeter.databinding.FragmentHistoryBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 历史记录页：查看每次测量的统计结果，支持导出 CSV 与清空 */
class HistoryFragment : Fragment() {

    private var _binding: FragmentHistoryBinding? = null
    private val binding get() = _binding!!

    private lateinit var adapter: HistoryAdapter

    private val writePermissionLauncher: ActivityResultLauncher<String> =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) exportCsv() else Toast.makeText(
                requireContext(), R.string.history_export_fail, Toast.LENGTH_LONG
            ).show()
        }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHistoryBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        adapter = HistoryAdapter()
        binding.recyclerView.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerView.adapter = adapter

        binding.btnExport.setOnClickListener { checkWritePermissionAndExport() }
        binding.btnClear.setOnClickListener { confirmClear() }
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    private fun reload() {
        val sessions = SessionStore.loadSessions(requireContext())
        adapter.submit(sessions)
        binding.emptyView.visibility = if (sessions.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun checkWritePermissionAndExport() {
        if (SessionStore.loadSessions(requireContext()).isEmpty()) {
            Toast.makeText(requireContext(), R.string.history_empty, Toast.LENGTH_SHORT).show()
            return
        }
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(
                requireContext(), Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            writePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }
        exportCsv()
    }

    private fun exportCsv() {
        val ok = SessionStore.exportCsv(requireContext(), SessionStore.loadSessions(requireContext()))
        Toast.makeText(
            requireContext(),
            if (ok) R.string.history_exported else R.string.history_export_fail,
            Toast.LENGTH_LONG
        ).show()
    }

    private fun confirmClear() {
        MaterialAlertDialogBuilder(requireContext())
            .setMessage(R.string.history_clear_confirm)
            .setPositiveButton(R.string.ok) { _, _ ->
                SessionStore.clearSessions(requireContext())
                reload()
                Toast.makeText(requireContext(), R.string.history_deleted, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    override fun onDestroyView() {
        binding.recyclerView.adapter = null
        _binding = null
        super.onDestroyView()
    }
}

/** 历史列表适配器 */
class HistoryAdapter : RecyclerView.Adapter<HistoryAdapter.ViewHolder>() {

    private var items: List<MeterSession> = emptyList()

    fun submit(sessions: List<MeterSession>) {
        items = sessions
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_session, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) = holder.bind(items[position])

    override fun getItemCount(): Int = items.size

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val typeIcon: ImageView = view.findViewById(R.id.typeIcon)
        private val titleText: TextView = view.findViewById(R.id.titleText)
        private val detailText: TextView = view.findViewById(R.id.detailText)
        private val avgText: TextView = view.findViewById(R.id.avgText)
        private val durationText: TextView = view.findViewById(R.id.durationText)

        fun bind(session: MeterSession) {
            val context = itemView.context
            val isLight = session.type == MeterType.LIGHT
            val unit = context.getString(if (isLight) R.string.unit_lux else R.string.unit_db)

            typeIcon.setImageResource(if (isLight) R.drawable.ic_light else R.drawable.ic_sound)
            titleText.text = context.getString(
                if (isLight) R.string.history_type_light else R.string.history_type_sound
            ) + " · " + SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
                .format(Date(session.startTime))

            detailText.text = context.getString(R.string.min_value) + " " + fmt(session.min) +
                    " · " + context.getString(R.string.max_value) + " " + fmt(session.max) +
                    " · " + context.getString(R.string.samples) + " " + session.count
            avgText.text = fmt(session.avg) + " " + unit
            durationText.text = formatDuration(session.durationMillis)
        }

        private fun fmt(value: Float): String =
            String.format(Locale.getDefault(), "%.1f", value)

        private fun formatDuration(ms: Long): String {
            val seconds = ms / 1_000
            return String.format("%02d:%02d", seconds / 60, seconds % 60)
        }
    }
}
