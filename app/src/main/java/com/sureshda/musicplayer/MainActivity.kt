package com.sureshda.musicplayer

import android.Manifest
import android.app.Activity
import android.content.ContentUris
import android.content.pm.PackageManager
import android.database.Cursor
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import java.io.IOException

private data class Song(val id: Long, val title: String, val artist: String, val uri: Uri)

class MainActivity : Activity() {
    private val songs = mutableListOf<Song>()
    private lateinit var songAdapter: SongAdapter
    private lateinit var songList: ListView
    private lateinit var songCount: TextView
    private lateinit var emptyMessage: TextView
    private lateinit var nowTitle: TextView
    private lateinit var nowArtist: TextView
    private lateinit var playButton: Button
    private lateinit var seekBar: SeekBar
    private lateinit var elapsedLabel: TextView
    private lateinit var durationLabel: TextView

    private var player: MediaPlayer? = null
    private var currentIndex = -1
    private var isPreparing = false
    private var playWhenReady = false
    private var userSeeking = false
    private val handler = Handler(Looper.getMainLooper())
    private val progressUpdater = object : Runnable {
        override fun run() {
            val activePlayer = player
            if (activePlayer != null && !isPreparing) {
                try {
                    val position = activePlayer.currentPosition
                    if (!userSeeking) seekBar.progress = position
                    elapsedLabel.text = formatTime(position)
                } catch (_: IllegalStateException) {
                    showPlaybackError()
                }
            }
            handler.postDelayed(this, 500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = 0xFF11140F.toInt()
        window.navigationBarColor = 0xFF11140F.toInt()
        buildScreen()
        handler.post(progressUpdater)
        loadSongsIfPermitted()
    }

    private fun buildScreen() {
        val background = 0xFF11140F.toInt()
        val muted = 0xFF9A9F91.toInt()
        val accent = 0xFFB8F36B.toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(28), dp(22), dp(12))
            setBackgroundColor(background)
        }

        root.addView(TextView(this).apply {
            text = "SURESH DA"
            textSize = 12f
            letterSpacing = 0.18f
            setTextColor(accent)
        })
        root.addView(TextView(this).apply {
            text = "Your music"
            textSize = 30f
            setTextColor(0xFFF4F5EF.toInt())
            setPadding(0, dp(4), 0, dp(2))
        })
        songCount = TextView(this).apply {
            text = "YOUR LIBRARY"
            textSize = 11f
            letterSpacing = 0.12f
            setTextColor(muted)
            setPadding(0, dp(16), 0, dp(8))
        }
        root.addView(songCount)

        val listContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF191D16.toInt())
            clipToOutline = true
        }
        emptyMessage = TextView(this).apply {
            text = "No music found on this device."
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(muted)
            setPadding(dp(20), dp(30), dp(20), dp(30))
        }
        listContainer.addView(emptyMessage)
        songList = ListView(this).apply {
            divider = null
            setBackgroundColor(0xFF191D16.toInt())
            isVerticalScrollBarEnabled = false
            visibility = View.GONE
        }
        songAdapter = SongAdapter()
        songList.adapter = songAdapter
        songList.setOnItemClickListener { _, _, position, _ -> playSong(position) }
        listContainer.addView(songList, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        root.addView(listContainer, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        val playerCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(15), dp(16), dp(10))
            setBackgroundColor(0xFF20251B.toInt())
        }
        nowTitle = TextView(this).apply {
            text = "Choose a song"
            textSize = 16f
            maxLines = 1
            setTextColor(0xFFF4F5EF.toInt())
        }
        nowArtist = TextView(this).apply {
            text = "Your local library"
            textSize = 13f
            maxLines = 1
            setTextColor(muted)
            setPadding(0, dp(3), 0, 0)
        }
        playerCard.addView(nowTitle)
        playerCard.addView(nowArtist)

        seekBar = SeekBar(this).apply {
            max = 1
            progressTintList = android.content.res.ColorStateList.valueOf(accent)
            thumbTintList = android.content.res.ColorStateList.valueOf(accent)
            setPadding(0, 0, 0, 0)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onStartTrackingTouch(bar: SeekBar) {
                    userSeeking = true
                }

                override fun onStopTrackingTouch(bar: SeekBar) {
                    userSeeking = false
                    if (!isPreparing) {
                        try {
                            player?.seekTo(bar.progress)
                        } catch (_: IllegalStateException) {
                            showPlaybackError()
                        }
                    }
                }

                override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                    if (fromUser) elapsedLabel.text = formatTime(value)
                }
            })
        }
        playerCard.addView(seekBar, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(28)
        ))
        val timeRow = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
        }
        elapsedLabel = timeLabel("0:00", muted)
        durationLabel = timeLabel("0:00", muted).apply { gravity = Gravity.END }
        timeRow.addView(elapsedLabel, LinearLayout.LayoutParams(0, dp(18), 1f))
        timeRow.addView(durationLabel, LinearLayout.LayoutParams(0, dp(18), 1f))
        playerCard.addView(timeRow)

        val controls = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, 0)
        }
        controls.addView(controlButton("⏮") { skip(-1) })
        playButton = controlButton("▶") { togglePlayback() }.apply {
            textSize = 22f
            setTextColor(background)
            setBackgroundColor(accent)
        }
        controls.addView(playButton, LinearLayout.LayoutParams(dp(54), dp(48)).apply {
            setMargins(dp(22), 0, dp(22), 0)
        })
        controls.addView(controlButton("⏭") { skip(1) })
        playerCard.addView(controls)

        root.addView(playerCard, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            setMargins(0, dp(12), 0, 0)
        })
        setContentView(root)
    }

    private fun timeLabel(text: String, color: Int) = TextView(this).apply {
        this.text = text
        textSize = 11f
        setTextColor(color)
    }

    private fun controlButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        textSize = 18f
        isAllCaps = false
        minWidth = 0
        minimumWidth = 0
        minHeight = 0
        minimumHeight = 0
        setPadding(dp(10), 0, dp(10), 0)
        setTextColor(0xFFF4F5EF.toInt())
        setBackgroundColor(0x00000000)
        setOnClickListener { action() }
    }

    private fun loadSongsIfPermitted() {
        val permission = if (Build.VERSION.SDK_INT >= 33) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        if (checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) {
            loadSongs()
        } else {
            requestPermissions(arrayOf(permission), REQUEST_AUDIO_PERMISSION)
        }
    }

    private fun loadSongs() {
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val loaded = mutableListOf<Song>()
        try {
            val cursor: Cursor? = contentResolver.query(
                collection,
                projection,
                selection,
                null,
                "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
            )
            cursor?.use {
                val idColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                while (it.moveToNext()) {
                    val id = it.getLong(idColumn)
                    val title = it.getString(titleColumn) ?: "Unknown title"
                    val artist = it.getString(artistColumn)
                        ?.takeUnless { name -> name == MediaStore.UNKNOWN_STRING }
                        ?: "Unknown artist"
                    loaded += Song(
                        id = id,
                        title = title,
                        artist = artist,
                        uri = ContentUris.withAppendedId(collection, id)
                    )
                }
            }
        } catch (_: SecurityException) {
            Toast.makeText(this, "Music library permission is required.", Toast.LENGTH_LONG).show()
        }
        songs.clear()
        songs.addAll(loaded)
        songAdapter.notifyDataSetChanged()
        songCount.text = if (songs.isEmpty()) "YOUR LIBRARY" else "${songs.size} SONGS"
        emptyMessage.visibility = if (songs.isEmpty()) View.VISIBLE else View.GONE
        songList.visibility = if (songs.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun playSong(index: Int) {
        if (index !in songs.indices) return
        releasePlayer()
        currentIndex = index
        val song = songs[index]
        nowTitle.text = song.title
        nowArtist.text = song.artist
        seekBar.progress = 0
        durationLabel.text = "0:00"
        elapsedLabel.text = "0:00"
        playWhenReady = true
        isPreparing = true
        playButton.text = "Ⅱ"
        songAdapter.notifyDataSetChanged()
        try {
            player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(this@MainActivity, song.uri)
                setOnPreparedListener { prepared ->
                    isPreparing = false
                    seekBar.max = prepared.duration.coerceAtLeast(1)
                    durationLabel.text = formatTime(prepared.duration)
                    if (playWhenReady) prepared.start()
                    playButton.text = if (playWhenReady) "Ⅱ" else "▶"
                }
                setOnCompletionListener {
                    if (currentIndex < songs.lastIndex) playSong(currentIndex + 1)
                    else {
                        playWhenReady = false
                        playButton.text = "▶"
                        seekBar.progress = 0
                    }
                }
                setOnErrorListener { _, _, _ ->
                    showPlaybackError()
                    true
                }
                prepareAsync()
            }
        } catch (_: IOException) {
            showPlaybackError()
        } catch (_: IllegalArgumentException) {
            showPlaybackError()
        } catch (_: SecurityException) {
            showPlaybackError()
        } catch (_: IllegalStateException) {
            showPlaybackError()
        }
    }

    private fun togglePlayback() {
        val activePlayer = player
        if (activePlayer == null) {
            if (songs.isNotEmpty()) playSong(0)
            return
        }
        playWhenReady = !playWhenReady
        if (!isPreparing) {
            try {
                if (playWhenReady) activePlayer.start() else activePlayer.pause()
            } catch (_: IllegalStateException) {
                showPlaybackError()
            }
        }
        playButton.text = if (playWhenReady) "Ⅱ" else "▶"
    }

    private fun skip(offset: Int) {
        if (songs.isEmpty()) return
        val next = if (currentIndex < 0) 0 else (currentIndex + offset).coerceIn(0, songs.lastIndex)
        playSong(next)
    }

    private fun releasePlayer() {
        isPreparing = false
        player?.release()
        player = null
    }

    private fun showPlaybackError() {
        isPreparing = false
        playWhenReady = false
        playButton.text = "▶"
        releasePlayer()
        Toast.makeText(this, "Unable to play this song.", Toast.LENGTH_SHORT).show()
    }

    private fun formatTime(milliseconds: Int): String {
        val seconds = (milliseconds / 1000).coerceAtLeast(0)
        return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_AUDIO_PERMISSION) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                loadSongs()
            } else {
                emptyMessage.text = "Allow music access to see songs on this device."
                Toast.makeText(this, "Music access was not granted.", Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(progressUpdater)
        releasePlayer()
        super.onDestroy()
    }

    private inner class SongAdapter : BaseAdapter() {
        override fun getCount() = songs.size
        override fun getItem(position: Int) = songs[position]
        override fun getItemId(position: Int) = songs[position].id

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val row = (convertView as? LinearLayout) ?: LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(15), dp(12), dp(15), dp(12))
                addView(TextView(this@MainActivity).apply {
                    text = "♪"
                    textSize = 20f
                    gravity = Gravity.CENTER
                    setTextColor(0xFFB8F36B.toInt())
                }, LinearLayout.LayoutParams(dp(38), dp(38)))
                val textColumn = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(12), 0, 0, 0)
                    addView(TextView(this@MainActivity).apply {
                        textSize = 14f
                        maxLines = 1
                        setTextColor(0xFFF4F5EF.toInt())
                    })
                    addView(TextView(this@MainActivity).apply {
                        textSize = 12f
                        maxLines = 1
                        setTextColor(0xFF9A9F91.toInt())
                        setPadding(0, dp(3), 0, 0)
                    })
                }
                addView(textColumn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            }
            val song = getItem(position)
            val textColumn = row.getChildAt(1) as LinearLayout
            (textColumn.getChildAt(0) as TextView).apply {
                text = song.title
                setTextColor(if (position == currentIndex) 0xFFB8F36B.toInt() else 0xFFF4F5EF.toInt())
            }
            (textColumn.getChildAt(1) as TextView).text = song.artist
            return row
        }
    }

    companion object {
        private const val REQUEST_AUDIO_PERMISSION = 102
    }
}
