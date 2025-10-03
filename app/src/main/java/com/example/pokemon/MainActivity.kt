package com.example.pokemon

import android.Manifest
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.lifecycle.lifecycleScope
import com.example.pokemon.data.AppDatabase
import com.example.pokemon.data.Creature
import org.osmdroid.config.Configuration
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.osmdroid.views.overlay.Polygon
import kotlin.random.Random

class MainActivity : AppCompatActivity(), SensorEventListener {

    private lateinit var mapView: MapView
    private lateinit var db: AppDatabase
    private lateinit var sensorManager: SensorManager
    private var stepCounterSensor: Sensor? = null
    private var steps = 0
    private lateinit var playerMarker: Marker
    private lateinit var prefs: SharedPreferences
    private lateinit var listener: SharedPreferences.OnSharedPreferenceChangeListener
    private var playerName: String = "You"
    private lateinit var txtSteps: TextView
    private lateinit var btnViewCaptured: Button
    private var initialStepCount: Int? = null
    private var lastAcceleration = 0f
    private var acceleration = 0f
    private var lastStepTime = 0L
//pokeball code
private lateinit var btnPokeball: ImageButton
    private val activeCreatures = mutableListOf<Marker>() // keep track of live creatures

    //pokedex

    private lateinit var compassView: ImageView
    private var lastPosition: GeoPoint? = null

    private val creatures = listOf(
        R.drawable.creature1,
        R.drawable.creature2,
        R.drawable.creature3,
        R.drawable.creature4,
        R.drawable.creature5,
        R.drawable.creature6,
        R.drawable.creature7,
        R.drawable.creature8,
        R.drawable.creature9,
        R.drawable.creature10,
        R.drawable.creature11,
        R.drawable.creature12,
        R.drawable.creature13,
        R.drawable.creature14,
        R.drawable.creature15,
        R.drawable.creature16
    )
    private val creatureNames = listOf("Fluffy", "Sparky", "Leafy", "Aqua",
        "Rocko",
        "Shadow",
        "Frosty",
        "Blaze",
        "Stormy",
        "Petal",
        "Bubble",
        "Boulder",
        "Nightfang",
        "Glacier",
        "Inferno",
        "Volt")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            if (ActivityCompat.checkSelfPermission(
                    this, Manifest.permission.ACTIVITY_RECOGNITION
                ) == PackageManager.PERMISSION_GRANTED
            ) {
                stepCounterSensor?.also { sensor ->
                    sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
                }
            } else {
                Toast.makeText(this, "Step counter permission not granted", Toast.LENGTH_SHORT).show()
            }
            if (stepCounterSensor == null) {
                Toast.makeText(this, "No step counter sensor available on this device", Toast.LENGTH_LONG).show()
            }


        }

        Configuration.getInstance().load(applicationContext, getSharedPreferences("prefs", MODE_PRIVATE))
        setContentView(R.layout.activity_main)
        //pokedex code
        val btnEncyclopedia = findViewById<Button>(R.id.btnEncyclopedia)
        btnEncyclopedia.setOnClickListener {
            startActivity(Intent(this, EncyclopediaActivity::class.java))
        }

        //pokeball code
        btnPokeball = findViewById(R.id.btnPokeball)

        btnPokeball.setOnClickListener {
            if (activeCreatures.isEmpty()) {
                Toast.makeText(this, "No creatures nearby!", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            // Find closest creature to player
            val closest = activeCreatures.minByOrNull {
                playerMarker.position.distanceToAsDouble(it.position)
            }

            if (closest != null && playerMarker.position.distanceToAsDouble(closest.position) < 60) {
                // within 60 meters
                val creatureName = closest.title?.removePrefix("A wild ")?.removeSuffix(" appeared!") ?: "Unknown"
                val spriteRes = creatures.getOrNull(creatureNames.indexOf(creatureName)) ?: R.drawable.default_creature

                captureCreature(creatureName, spriteRes)

                mapView.overlays.remove(closest)
                activeCreatures.remove(closest)
                mapView.invalidate()
            } else {
                Toast.makeText(this, "No creatures in range!", Toast.LENGTH_SHORT).show()
            }
        }

//        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
//
//// Try hardware step counter first
//        stepCounterSensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
//
//        if (stepCounterSensor == null) {
//            // Fallback: use accelerometer for step detection
//            stepCounterSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
//            Toast.makeText(this, "Using accelerometer-based step detection", Toast.LENGTH_LONG).show()
//        }

        //added this line below
        prefs = androidx.preference.PreferenceManager.getDefaultSharedPreferences(this)
        playerName = prefs.getString("pref_avatar_name", "You") ?: "You"
        listener = SharedPreferences.OnSharedPreferenceChangeListener { sharedPrefs, key ->
            when (key) {
                "pref_avatar_name" -> {
                    playerName = sharedPrefs.getString(key, "You") ?: "You"
                    playerMarker.title = playerName  // Update marker title
                    mapView.invalidate()
                }

                "pref_avatar_size" -> {
                    val sizePref = sharedPrefs.getString(key, "medium")
                    val avatarSize = when (sizePref) {
                        "small" -> 128
                        "medium" -> 200
                        "large" -> 300
                        else -> 200
                    }

                    // Recreate the avatar bitmap
                    val originalBitmap = android.graphics.BitmapFactory.decodeResource(resources, R.drawable.player_avatar)
                    val scaledBitmap = android.graphics.Bitmap.createScaledBitmap(originalBitmap, avatarSize, avatarSize, true)
                    originalBitmap.recycle()
                    val playerIcon = android.graphics.drawable.BitmapDrawable(resources, scaledBitmap)

                    playerMarker.icon = playerIcon
                    mapView.invalidate()
                }

                "pref_map_rotation" -> {
                    val rotationEnabled = sharedPrefs.getBoolean(key, true)
                    if (rotationEnabled) {
                        mapView.setMapOrientation(-45f, false)
                    } else {
                        mapView.setMapOrientation(0f, false)
                    }
                }

                "pref_map_theme" -> {
                    when (sharedPrefs.getString(key, "default")) {
                        "default" -> mapView.setTileSource(org.osmdroid.tileprovider.tilesource.TileSourceFactory.MAPNIK)
                        "satellite" -> mapView.setTileSource(org.osmdroid.tileprovider.tilesource.TileSourceFactory.USGS_SAT)
                        "dark" -> mapView.setTileSource(org.osmdroid.tileprovider.tilesource.TileSourceFactory.OpenTopo)
                    }
                }
            }
        }



        db = AppDatabase.getDatabase(this)


        mapView = findViewById(R.id.mapView)
        mapView.setMultiTouchControls(true)
        mapView.isTilesScaledToDpi = true
        mapView.isHorizontalMapRepetitionEnabled = false
        mapView.isVerticalMapRepetitionEnabled = false
        mapView.minZoomLevel = 17.0
        mapView.maxZoomLevel = 20.0

        val mapController = mapView.controller
        val playerPosition = GeoPoint(-33.9249, 18.4241)
        mapController.setZoom(18.0)
        mapController.setCenter(playerPosition)

        // Apply map theme from settings
        //added this 2
        when (prefs.getString("pref_map_theme", "default")) {
            "default" -> mapView.setTileSource(org.osmdroid.tileprovider.tilesource.TileSourceFactory.MAPNIK)
            "satellite" -> mapView.setTileSource(org.osmdroid.tileprovider.tilesource.TileSourceFactory.USGS_SAT)
            "dark" -> mapView.setTileSource(org.osmdroid.tileprovider.tilesource.TileSourceFactory.OpenTopo)
        }

        // Rotate map for street-level perspective

       // mapView.setMapOrientation(-45f, false)
// Apply map rotation setting
        val rotationEnabled = prefs.getBoolean("pref_map_rotation", true)
        if (rotationEnabled) {
            mapView.setMapOrientation(-45f, false)
        } else {
            mapView.setMapOrientation(0f, false)
        }

        // Animate zoom slightly
        mapController.animateTo(playerPosition, 19.0, 2000L)

        // -------------------
        // Player marker with SCALED bitmap
//        val originalBitmap = android.graphics.BitmapFactory.decodeResource(resources, R.drawable.player_avatar)
//        val scaledBitmap = android.graphics.Bitmap.createScaledBitmap(originalBitmap, 300, 300, true)
//        val playerIcon = android.graphics.drawable.BitmapDrawable(resources, scaledBitmap)
//
//        val playerMarker = Marker(mapView).apply {
//            position = playerPosition
//            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
//            title = "You"
//            icon = playerIcon
//        }
//        mapView.overlays.add(playerMarker)
        // Apply avatar size setting
        val sizePref = prefs.getString("pref_avatar_size", "medium")
        val avatarSize = when (sizePref) {
            "small" -> 128
            "medium" -> 200
            "large" -> 300
            else -> 200
        }

        val originalBitmap = android.graphics.BitmapFactory.decodeResource(resources, R.drawable.player_avatar)
        val scaledBitmap = android.graphics.Bitmap.createScaledBitmap(originalBitmap, avatarSize, avatarSize, true)
        originalBitmap.recycle() // free memory
        val playerIcon = android.graphics.drawable.BitmapDrawable(resources, scaledBitmap)

//        val playerMarker = Marker(mapView).apply {
//            position = playerPosition
//            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
//            title = "You"
//            icon = playerIcon
//        }
//        mapView.overlays.add(playerMarker)

// Get avatar name from preferences
        val avatarName = prefs.getString("pref_avatar_name", "You") ?: "You"

// Create player marker with avatar size and name
//        playerMarker = Marker(mapView).apply {
//            position = playerPosition
//            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
//            title = avatarName  // <-- use preference here
//            icon = playerIcon
//        }
//        mapView.overlays.add(playerMarker)
//
//        playerMarker.setOnMarkerClickListener { marker, _ ->
//            AlertDialog.Builder(this)
//                .setTitle("Avatar Info")
//                .setMessage(marker.title ?: "You")
//                .setPositiveButton("OK", null)
//                .show()
//            true
//        }



        playerMarker = Marker(mapView).apply {
            position = playerPosition
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            title = avatarName
            icon = playerIcon

            // Only show dialog for player marker
//            setOnMarkerClickListener { marker, _ ->
//                AlertDialog.Builder(this@MainActivity)
//                    .setTitle("Avatar Info")
//                    .setMessage(marker.title)  // this will show avatarName
//                    .setPositiveButton("OK", null)
//                    .show()
//                true  // consume click
//            }
        }
        mapView.overlays.add(playerMarker)

        compassView = findViewById(R.id.compassView)
        lastPosition = playerMarker.position


// Player name overlay
        playerName = prefs.getString("pref_avatar_name", "You") ?: "You"

        val nameOverlay = object : org.osmdroid.views.overlay.Overlay() {
            override fun draw(canvas: android.graphics.Canvas, mapView: MapView, shadow: Boolean) {
                if (shadow) return

                val paint = android.graphics.Paint().apply {
                    color = android.graphics.Color.BLACK
                    textSize = 40f
                    isAntiAlias = true
                    textAlign = android.graphics.Paint.Align.CENTER
                }

                val screenPoint = mapView.projection.toPixels(playerMarker.position, null)
                canvas.drawText(playerName, screenPoint.x.toFloat(), screenPoint.y - 50f, paint)
            }
        }

// Add overlay to map
        mapView.overlays.add(nameOverlay)


        // -------------------
        // Circle overlay around player
        val playerRadius = Polygon(mapView).apply {
            points = Polygon.pointsAsCircle(playerMarker.position, 50.0)
            outlinePaint.color = android.graphics.Color.parseColor("#448AFF")
            outlinePaint.strokeWidth = 4f
            fillPaint.color = android.graphics.Color.parseColor("#33448AFF")
        }
        mapView.overlays.add(playerRadius)

        // -------------------
        // Remove scaling on zoom entirely
        mapView.addMapListener(object : org.osmdroid.events.MapListener {
            override fun onScroll(event: org.osmdroid.events.ScrollEvent?) = true
            override fun onZoom(event: org.osmdroid.events.ZoomEvent?) = true
        })

        // -------------------
        // Tap-to-move player (without MapEventsOverlay)
        mapView.setOnTouchListener { _, event ->
            if (event.action == android.view.MotionEvent.ACTION_UP) {
                val geoPoint = mapView.projection.fromPixels(event.x.toInt(), event.y.toInt()) as GeoPoint

                // Move player
                playerMarker.position = geoPoint

                // Update circle radius
                playerRadius.points = Polygon.pointsAsCircle(geoPoint, 25.0)
                steps++
                txtSteps.text = "Steps: $steps"
                lastPosition?.let { last ->
                    val dx = geoPoint.longitude - last.longitude
                    val dy = geoPoint.latitude - last.latitude
                    val angle = Math.toDegrees(Math.atan2(dy, dx)).toFloat()
                    compassView.rotation = angle
                }
                lastPosition = geoPoint
                mapView.invalidate()
            }
            false // return false so markers are still clickable
        }

        // -------------------
        // Step counter & captured creatures button
        txtSteps = findViewById(R.id.txtSteps)
        btnViewCaptured = findViewById(R.id.btnViewCaptured)
//Added this val btn settings
        val btnSettings = findViewById<Button>(R.id.btnSettings)
        btnSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }


        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
        stepCounterSensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)

        btnViewCaptured.setOnClickListener { showCapturedCreatures() }

        // Spawn creatures after 5 sec
        mapView.postDelayed({ spawnRandomCreature() }, 5000)
    }



    override fun onResume() {
        super.onResume()

        // Re-register step counter
        stepCounterSensor?.also { sensor ->
            sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
        }

        // RELOAD ALL SETTINGS

        // 1. Avatar Name
        playerName = prefs.getString("pref_avatar_name", "You") ?: "You"
        playerMarker.title = playerName

        // 2. Avatar Size
        val sizePref = prefs.getString("pref_avatar_size", "medium")
        val avatarSize = when (sizePref) {
            "small" -> 128
            "medium" -> 200
            "large" -> 300
            else -> 200
        }

        val originalBitmap = android.graphics.BitmapFactory.decodeResource(resources, R.drawable.player_avatar)
        val scaledBitmap = android.graphics.Bitmap.createScaledBitmap(originalBitmap, avatarSize, avatarSize, true)
        originalBitmap.recycle()
        val playerIcon = android.graphics.drawable.BitmapDrawable(resources, scaledBitmap)
        playerMarker.icon = playerIcon

        // 3. Map Rotation
        val rotationEnabled = prefs.getBoolean("pref_map_rotation", true)
        if (rotationEnabled) {
            mapView.setMapOrientation(-45f, false)
        } else {
            mapView.setMapOrientation(0f, false)
        }

        // 4. Map Theme
        when (prefs.getString("pref_map_theme", "default")) {
            "default" -> mapView.setTileSource(org.osmdroid.tileprovider.tilesource.TileSourceFactory.MAPNIK)
            "satellite" -> mapView.setTileSource(org.osmdroid.tileprovider.tilesource.TileSourceFactory.USGS_SAT)
            "dark" -> mapView.setTileSource(org.osmdroid.tileprovider.tilesource.TileSourceFactory.OpenTopo)
        }

        // Refresh the map
        mapView.invalidate()
    }

//    override fun onPause() {
//        super.onPause()
//        sensorManager.unregisterListener(this)
//    }
override fun onPause() {
    super.onPause()
    prefs.unregisterOnSharedPreferenceChangeListener(listener)
    sensorManager.unregisterListener(this)
}
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 101) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "Permission granted for step counter", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Permission denied. Step counter won't work.", Toast.LENGTH_SHORT).show()
            }
        }
    }





    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return

        if (event.sensor.type == Sensor.TYPE_STEP_COUNTER) {
            // Hardware step counter
            val totalSteps = event.values[0].toInt()
            if (initialStepCount == null) initialStepCount = totalSteps
            val stepsSinceStart = totalSteps - (initialStepCount ?: totalSteps)
            txtSteps.text = "Steps: $stepsSinceStart"
        }

        if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
            // Accelerometer-based step detection
            val x = event.values[0]
            val y = event.values[1]
            val z = event.values[2]

            val g = Math.sqrt((x*x + y*y + z*z).toDouble()).toFloat()
            acceleration = g - lastAcceleration
            lastAcceleration = g

            val now = System.currentTimeMillis()
            if (acceleration > 1.2 && now - lastStepTime > 300) { // threshold and debounce
                steps++
                lastStepTime = now
                txtSteps.text = "Steps: $steps"
            }
        }
    }



    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun spawnRandomCreature() {
        if (!::playerMarker.isInitialized) {
            mapView.postDelayed({ spawnRandomCreature() }, 10000)
            return
        }

        val index = Random.nextInt(creatures.size)
        val creatureDrawableRes = creatures[index]
        val creatureName = creatureNames[index]

        // Get player position
        val playerPos = playerMarker.position

        val lat = playerPos.latitude + Random.nextDouble(-0.001, 0.001)
        val lon = playerPos.longitude + Random.nextDouble(-0.001, 0.001)

        // Create a small bitmap for the creature marker (e.g., 64x64)
        val originalBitmap = BitmapFactory.decodeResource(resources, creatureDrawableRes)
        val scaledBitmap = Bitmap.createScaledBitmap(originalBitmap, 130, 130, true) // smaller size
        originalBitmap.recycle()
        val creatureIcon = BitmapDrawable(resources, scaledBitmap)

        val marker = Marker(mapView).apply {
            position = GeoPoint(lat, lon)
            title = creatureName
            icon = creatureIcon
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
        }

        mapView.overlays.add(marker)
        activeCreatures.add(marker)
        mapView.invalidate()


        // calculate bearing -> direction relative to player
        val direction = try {
            val bearing = playerPos.bearingTo(marker.position)
            bearingToDirection(bearing)
        } catch (e: Exception) {
            "nearby"
        }

        Toast.makeText(
            this,
            "A wild $creatureName appeared to the $direction!",
            Toast.LENGTH_LONG
        ).show()

        // Marker click for capture
        marker.setOnMarkerClickListener { _, _ ->
            AlertDialog.Builder(this)
                .setTitle("A wild $creatureName appeared!")
                .setMessage("Do you want to capture it?")
                .setPositiveButton("Capture") { _, _ ->
                    captureCreature(creatureName, creatureDrawableRes)
                    mapView.overlays.remove(marker)
                    mapView.invalidate()
                }
                .setNegativeButton("Ignore", null)
                .show()
            true
        }

        // Respawn interval = 30 sec
        mapView.postDelayed({ spawnRandomCreature() }, 30000)
    }



    // Helper: use Double because GeoPoint.bearingTo returns Double
    private fun bearingToDirection(bearing: Double): String {
        val b = (bearing + 360) % 360
        return when {
            b >= 337.5 || b < 22.5 -> "North"
            b >= 22.5 && b < 67.5 -> "Northeast"
            b >= 67.5 && b < 112.5 -> "East"
            b >= 112.5 && b < 157.5 -> "Southeast"
            b >= 157.5 && b < 202.5 -> "South"
            b >= 202.5 && b < 247.5 -> "Southwest"
            b >= 247.5 && b < 292.5 -> "West"
            b >= 292.5 && b < 337.5 -> "Northwest"
            else -> "Unknown"
        }
    }


    private fun captureCreature(name: String, sprite: Int) {
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    db.creatureDao().insert(Creature(name = name, sprite = sprite))
                }
                Toast.makeText(this@MainActivity, "$name captured!", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Log.e("MainActivity", "Failed to capture creature", e)
                Toast.makeText(this@MainActivity, "Failed to capture $name", Toast.LENGTH_SHORT).show()
            }
        }
    }
    private fun showCapturedCreatures() {
        lifecycleScope.launch(Dispatchers.IO) {
            val creatures = db.creatureDao().getAll()  // suspend function
            val names = creatures.map { it.name }.toTypedArray()

            withContext(Dispatchers.Main) {
                if (names.isEmpty()) {
                    Toast.makeText(this@MainActivity, "No creatures captured yet.", Toast.LENGTH_SHORT).show()
                    return@withContext
                }

                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Captured Creatures")
                    .setItems(names, null) // just show the list
                    .setPositiveButton("OK", null)
                    .show()
            }
        }
    }


}