package com.juliabianchi.car_locaion.presentation

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.os.Bundle
import android.os.Looper
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.WrongLocation
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.TimeText
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.CircularProgressIndicator
import androidx.wear.compose.material.SwipeToDismissBox
import androidx.wear.compose.foundation.rememberSwipeToDismissBoxState
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults

import com.google.android.gms.location.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// Gerenciamento do DataStore (nível superior)
private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "parked_location")

// Chaves para salvar lat/long
private val KEY_LATITUDE = doublePreferencesKey("parked_latitude")
private val KEY_LONGITUDE = doublePreferencesKey("parked_longitude")

// --- Repositório para salvar/ler dados ---
class LocationRepository(private val dataStore: DataStore<Preferences>) {

    // Salva a localização
    suspend fun saveLocation(location: Location) {
        dataStore.edit { preferences ->
            preferences[KEY_LATITUDE] = location.latitude
            preferences[KEY_LONGITUDE] = location.longitude
        }
    }

    // Limpa a localização
    suspend fun clearLocation() {
        dataStore.edit { preferences ->
            preferences.remove(KEY_LATITUDE)
            preferences.remove(KEY_LONGITUDE)
        }
    }

    // Expõe a localização salva como um Flow. Emite null se não houver local salvo.
    val savedLocation: Flow<Location?> = dataStore.data.map { preferences ->
        val lat = preferences[KEY_LATITUDE]
        val lon = preferences[KEY_LONGITUDE]
        if (lat != null && lon != null) {
            Location("").apply { // Cria um provedor fictício
                latitude = lat
                longitude = lon
            }
        } else {
            null
        }
    }
}

// --- ViewModel para gerenciar o estado e a lógica ---
class LocationViewModel(
    application: Application,
    private val repository: LocationRepository
) : ViewModel(), SensorEventListener {

    // Estados da UI
    private val _currentLocation = MutableStateFlow<Location?>(null)
    val currentLocation = _currentLocation.asStateFlow()

    private val _deviceHeading = MutableStateFlow(0f)
    val deviceHeading = _deviceHeading.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage = _toastMessage.asStateFlow()

    // Expõe o local salvo do repositório
    val savedLocation = repository.savedLocation

    // Clientes de API
    private var fusedLocationClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(application)
    private var sensorManager: SensorManager =
        application.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private var rotationSensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

    // Callback para atualizações de localização
    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(locationResult: LocationResult) {
            locationResult.lastLocation?.let {
                _currentLocation.value = it
            }
        }
    }

    init {
        startSensorUpdates()
    }

    // --- Lógica de Localização ---
    @SuppressWarnings("MissingPermission") // A permissão é verificada na UI
    fun startLocationUpdates() {
        val locationRequest = LocationRequest.Builder(
            Priority.PRIORITY_HIGH_ACCURACY, 5000 // Atualiza a cada 5 segundos
        ).build()

        try {
            fusedLocationClient.requestLocationUpdates(
                locationRequest,
                locationCallback,
                Looper.getMainLooper()
            )
        } catch (e: SecurityException) {
            _toastMessage.value = "Erro de permissão ao iniciar localização."
        }
    }

    @SuppressWarnings("MissingPermission")
    fun saveCurrentLocation() {
        try {
            fusedLocationClient.lastLocation.addOnSuccessListener { location: Location? ->
                if (location != null) {
                    viewModelScope.launch {
                        repository.saveLocation(location)
                        _toastMessage.value = "Localização salva!"
                    }
                } else {
                    _toastMessage.value = "Não foi possível obter a localização."
                }
            }.addOnFailureListener {
                _toastMessage.value = "Falha ao obter localização."
            }
        } catch (e: SecurityException) {
            _toastMessage.value = "Erro de permissão ao salvar."
        }
    }

    fun clearLocation() {
        viewModelScope.launch {
            repository.clearLocation()
            _toastMessage.value = "Localização limpa."
        }
    }

    // --- Lógica de Sensores (Bússola) ---
    private fun startSensorUpdates() {
        rotationSensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type == Sensor.TYPE_ROTATION_VECTOR) {
            val rotationMatrix = FloatArray(9)
            SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
            val orientationAngles = FloatArray(3)
            SensorManager.getOrientation(rotationMatrix, orientationAngles)
            // Converte radianos para graus e normaliza
            var heading = Math.toDegrees(orientationAngles[0].toDouble()).toFloat()
            heading = (heading + 360) % 360 // Garante valor positivo
            _deviceHeading.value = heading
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    // Limpa os listeners ao fechar o ViewModel
    override fun onCleared() {
        super.onCleared()
        fusedLocationClient.removeLocationUpdates(locationCallback)
        sensorManager.unregisterListener(this)
    }

    // Factory para injetar o repositório no ViewModel
    companion object {
        fun provideFactory(
            application: Application,
            repository: LocationRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                if (modelClass.isAssignableFrom(LocationViewModel::class.java)) {
                    return LocationViewModel(application, repository) as T
                }
                throw IllegalArgumentException("Classe ViewModel desconhecida")
            }
        }
    }
}


// --- Activity Principal ---
class MainActivity : ComponentActivity() {

    private lateinit var viewModel: LocationViewModel

    // Launcher para pedir permissão
    private val requestPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted: Boolean ->
            if (isGranted) {
                // Permissão concedida, podemos iniciar as atualizações
                viewModel.startLocationUpdates()
                viewModel.saveCurrentLocation() // Tenta salvar imediatamente após conceder
            } else {
                // Permissão negada, informar o usuário
                Toast.makeText(this, "Permissão de localização negada.", Toast.LENGTH_LONG).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Inicializa o repositório e o ViewModel
        val repository = LocationRepository(dataStore)
        viewModel = ViewModelProvider(
            this,
            LocationViewModel.provideFactory(application, repository)
        )[LocationViewModel::class.java]

        setContent {
            WearApp(viewModel, onCheckPermissionAndSave = ::checkPermissionAndSave)
        }

        // Verifica a permissão na inicialização, se já tiver, inicia o GPS
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED) {
            viewModel.startLocationUpdates()
        }
    }

    private fun checkPermissionAndSave() {
        when {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED -> {
                // Permissão já concedida, apenas salva
                viewModel.saveCurrentLocation()
            }
            shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION) -> {
                // Explicar por que a permissão é necessária (idealmente com uma tela)
                // Por simplicidade, pedimos novamente
                requestPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            }
            else -> {
                // Pedir permissão
                requestPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            }
        }
    }
}

// --- Composables da UI ---

@Composable
fun WearApp(viewModel: LocationViewModel, onCheckPermissionAndSave: () -> Unit) {
    MaterialTheme {
        // Coleta o estado do ViewModel de forma segura
        val savedLocation by viewModel.savedLocation.collectAsStateWithLifecycle(initialValue = null)
        val currentLocation by viewModel.currentLocation.collectAsStateWithLifecycle()
        val deviceHeading by viewModel.deviceHeading.collectAsStateWithLifecycle()
        val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()

        val context = LocalContext.current

        // Exibe Toasts vindos do ViewModel
        LaunchedEffect(toastMessage) {
            toastMessage?.let {
                Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
                viewModel.clearToast()
            }
        }

        // Garante que o SwipeToDismiss funcione
        // Correção: Usando o state da 'foundation' com o componente da 'material'
        val swipeDismissState = rememberSwipeToDismissBoxState() // Agora usa a importação da foundation
        SwipeToDismissBox( // Agora usa a importação da material
            state = swipeDismissState,
            onDismissed = { /* Pode fechar o app se desejar */ },
            backgroundKey = "background"
        ) { isBackground ->
            if (isBackground) {
                Box(modifier = Modifier.fillMaxSize()) // Fundo vazio
            } else {
                // Lógica de navegação simples baseada no estado
                if (savedLocation == null) {
                    SaveLocationScreen(
                        onSaveClick = onCheckPermissionAndSave
                    )
                } else {
                    FindCarScreen(
                        savedLocation = savedLocation!!,
                        currentLocation = currentLocation,
                        deviceHeading = deviceHeading,
                        onClearClick = {
                            viewModel.clearLocation()
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun SaveLocationScreen(onSaveClick: () -> Unit) {
    Scaffold(
        timeText = { TimeText(modifier = Modifier.padding(top = 8.dp)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Onde Estacionei?",
                textAlign = TextAlign.Center,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onSaveClick,
                modifier = Modifier
                    .fillMaxWidth(0.8f),
                colors = ButtonDefaults.buttonColors(
                    backgroundColor = MaterialTheme.colors.primary
                )
            ) {

                Text(
                    text = "Estacionei Aqui",
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 4.dp)

                )
            }
        }
    }
}


@Composable
fun FindCarScreen(
    savedLocation: Location,
    currentLocation: Location?,
    deviceHeading: Float,
    onClearClick: () -> Unit
) {
    Scaffold(
        timeText = { TimeText(modifier = Modifier.padding(top = 8.dp)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (currentLocation == null) {
                // Estado de carregamento
                Text(
                    text = "Aguardando GPS...",
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(12.dp))
                CircularProgressIndicator(
                    modifier = Modifier.size(48.dp),
                    strokeWidth = 4.dp
                )
            } else {
                // Calcula distância e direção
                val distance = currentLocation.distanceTo(savedLocation)
                val bearing = currentLocation.bearingTo(savedLocation)
                // Ajusta a rotação da seta:
                // Seta (bearing) - Direção do Relógio (heading) = Rotação a ser mostrada
                val rotation = (bearing - deviceHeading)

                // 1. Texto da Distância
                Text(
                    text = "${distance.roundToInt()} m",
                    textAlign = TextAlign.Center,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colors.primary
                )
                Spacer(modifier = Modifier.height(12.dp))

                // 2. Seta de Direção
                Icon(
                    imageVector = Icons.Filled.Navigation,
                    contentDescription = "Direção",
                    modifier = Modifier
                        .size(64.dp)
                        .rotate(rotation), // Aplica a rotação calculada
                    tint = MaterialTheme.colors.primary
                )
                Spacer(modifier = Modifier.height(12.dp))

                // 3. Botão de Limpar (Corrigido para usar Chip)
                Chip(
                    onClick = onClearClick,
                    label = { Text("Limpar") },
                    icon = {
                        Icon(
                            imageVector = Icons.Filled.WrongLocation,
                            contentDescription = "Limpar",
                            modifier = Modifier.size(ChipDefaults.SmallIconSize)
                        )
                    },
                    colors = ChipDefaults.chipColors(
                        backgroundColor = Color.DarkGray
                    ),
                    modifier = Modifier.fillMaxWidth(0.8f) // Ocupa 80% da largura
                )
            }
        }
    }
}