package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.DateKeys
import com.example.data.EstimatedFoodItem
import com.example.data.ImageUtils
import com.example.data.MealType
import com.example.data.ScanMode
import com.example.data.ScannedPlateItem
import com.example.viewmodel.FoodScanState
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FoodScannerSheet(
    dateKey: String,
    initialMode: ScanMode = ScanMode.LABEL,
    scanState: FoodScanState,
    isSaving: Boolean,
    onScanLabel: (Bitmap, MealType) -> Unit,
    onScanPlate: (Bitmap, MealType, String) -> Unit,
    onResetScan: () -> Unit,
    onSaveItems: (MealType, List<EstimatedFoodItem>) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedMode by remember(initialMode) { mutableStateOf(initialMode) }
    var selectedMealType by remember { mutableStateOf(DateKeys.suggestedMealForNow()) }
    var plateHint by remember { mutableStateOf("") }
    var capturedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var pendingCameraUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCameraFilePath by rememberSaveable { mutableStateOf<String?>(null) }
    var localError by remember { mutableStateOf<String?>(null) }
    var isDecodingImage by remember { mutableStateOf(false) }

    val editablePlateItems = remember { mutableStateListOf<ScannedPlateItem>() }

    LaunchedEffect(scanState) {
        when (scanState) {
            is FoodScanState.LabelReady -> {
                selectedMealType = scanState.result.suggestedMealType
            }
            is FoodScanState.PlateReady -> {
                editablePlateItems.clear()
                editablePlateItems.addAll(scanState.result.items)
                scanState.result.items.firstOrNull()?.suggestedMealType?.let {
                    selectedMealType = it
                }
            }
            else -> Unit
        }
    }

    fun analyzeBitmap(bitmap: Bitmap) {
        localError = null
        if (selectedMode == ScanMode.LABEL) {
            onScanLabel(bitmap, selectedMealType)
        } else {
            onScanPlate(bitmap, selectedMealType, plateHint)
        }
    }

    fun handleImageUri(uri: Uri, backingFile: File? = null) {
        scope.launch {
            isDecodingImage = true
            localError = null
            onResetScan()
            editablePlateItems.clear()
            val result = ImageUtils.loadScaledBitmap(context, uri, backingFile)
            isDecodingImage = false
            result.fold(
                onSuccess = { bitmap ->
                    capturedBitmap = bitmap
                    analyzeBitmap(bitmap)
                },
                onFailure = { error ->
                    localError = error.localizedMessage ?: "Failed to load photo. Please try again."
                },
            )
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val uriStr = pendingCameraUriString
        val filePath = pendingCameraFilePath
        if (success && uriStr != null) {
            handleImageUri(
                uri = Uri.parse(uriStr),
                backingFile = filePath?.let { File(it) },
            )
        }
    }

    val pickMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            handleImageUri(uri)
        }
    }

    fun launchCameraCapture() {
        runCatching {
            val (uri, file) = ImageUtils.createTempScanImageUri(context)
            pendingCameraUriString = uri.toString()
            pendingCameraFilePath = file.absolutePath
            takePictureLauncher.launch(uri)
        }.onFailure { error ->
            localError = error.localizedMessage ?: "Unable to open camera on this device."
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            launchCameraCapture()
        } else {
            localError = "Camera permission is needed to take a photo. You can still choose a photo from your gallery."
        }
    }

    fun onTakePhotoClick() {
        localError = null
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            launchCameraCapture()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            onResetScan()
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.action_scan_food),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Text(
                        text = DateKeys.friendlyTitle(dateKey),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = {
                        onResetScan()
                        onDismiss()
                    },
                    modifier = Modifier.testTag("close_scanner_sheet_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_close_sheet),
                    )
                }
            }

            // Mode selector: Packet / Label vs Plate / Meal
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ScanModeChip(
                    selected = selectedMode == ScanMode.LABEL,
                    icon = Icons.Rounded.QrCodeScanner,
                    title = stringResource(R.string.scan_label_title),
                    subtitle = "Nutrition & grams",
                    onClick = {
                        if (selectedMode != ScanMode.LABEL) {
                            selectedMode = ScanMode.LABEL
                            onResetScan()
                            editablePlateItems.clear()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("scan_mode_label_chip"),
                )
                ScanModeChip(
                    selected = selectedMode == ScanMode.PLATE,
                    icon = Icons.Rounded.Restaurant,
                    title = stringResource(R.string.scan_plate_title),
                    subtitle = "Portion & size",
                    onClick = {
                        if (selectedMode != ScanMode.PLATE) {
                            selectedMode = ScanMode.PLATE
                            onResetScan()
                            editablePlateItems.clear()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("scan_mode_plate_chip"),
                )
            }

            // Meal selector
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                MealType.entries.forEach { meal ->
                    FilterChip(
                        selected = selectedMealType == meal,
                        onClick = { selectedMealType = meal },
                        label = { Text(meal.label) },
                        leadingIcon = if (meal == MealType.DRINK) {
                            {
                                Icon(
                                    imageVector = Icons.Rounded.LocalCafe,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        } else null,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                        ),
                    )
                }
            }

            // Optional portion hint for Plate mode
            if (selectedMode == ScanMode.PLATE) {
                OutlinedTextField(
                    value = plateHint,
                    onValueChange = { plateHint = it.take(160) },
                    label = { Text("Optional size / quantity hint") },
                    placeholder = { Text("e.g., small bowl, 2 chapatis, shared with 2") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("plate_hint_input"),
                )
            }

            // Camera preview / capture area
            val previewBitmap = capturedBitmap
            if (previewBitmap == null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (selectedMode == ScanMode.LABEL) Icons.Rounded.QrCodeScanner else Icons.Rounded.CameraAlt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                        Text(
                            text = if (selectedMode == ScanMode.LABEL) {
                                "Point at the nutrition table & ingredients"
                            } else {
                                "Capture the full plate, bowl, or food items"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = if (selectedMode == ScanMode.LABEL) {
                                "We read calories, macros, and ingredients, then ask how many grams you ate."
                            } else {
                                "We identify each item and estimate calories from its visible size and quantity."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Button(
                                onClick = ::onTakePhotoClick,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("scanner_take_photo_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CameraAlt,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.scan_take_photo))
                            }
                            FilledTonalButton(
                                onClick = {
                                    pickMediaLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("scanner_choose_photo_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PhotoLibrary,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.scan_choose_photo))
                            }
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Image(
                        bitmap = previewBitmap.asImageBitmap(),
                        contentDescription = stringResource(R.string.cd_scanned_preview),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(190.dp),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = ::onTakePhotoClick,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CameraAlt,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.scan_retake_photo))
                    }
                    OutlinedButton(
                        onClick = {
                            pickMediaLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Gallery")
                    }
                    FilledTonalButton(
                        onClick = { analyzeBitmap(previewBitmap) },
                        enabled = scanState !is FoodScanState.Scanning && !isDecodingImage,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = "Analyze photo",
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Scan")
                    }
                }
            }

            if (isDecodingImage || scanState is FoodScanState.Scanning) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.5.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Column {
                            Text(
                                text = if (selectedMode == ScanMode.LABEL) {
                                    "Reading nutrition facts & ingredients..."
                                } else {
                                    "Estimating items, portions & calories..."
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "This usually takes a few seconds.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            val errorText = localError ?: (scanState as? FoodScanState.Error)?.message
            if (!errorText.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = errorText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            when (scanState) {
                is FoodScanState.LabelReady -> {
                    LabelScanResultSection(
                        result = scanState.result,
                        selectedMealType = selectedMealType,
                        isSaving = isSaving,
                        onSave = { item -> onSaveItems(selectedMealType, listOf(item)) },
                    )
                }
                is FoodScanState.PlateReady -> {
                    PlateScanResultSection(
                        mealSummary = scanState.result.mealSummary,
                        portionNote = scanState.result.portionNote,
                        items = editablePlateItems,
                        selectedMealType = selectedMealType,
                        isSaving = isSaving,
                        onUpdateMultiplier = { idx, mult ->
                            if (idx in editablePlateItems.indices) {
                                editablePlateItems[idx] = editablePlateItems[idx].copy(quantityMultiplier = mult)
                            }
                        },
                        onRemoveItem = { idx ->
                            if (idx in editablePlateItems.indices) {
                                editablePlateItems.removeAt(idx)
                            }
                        },
                        onSave = { items -> onSaveItems(selectedMealType, items) },
                    )
                }
                else -> Unit
            }
        }
    }
}

@Composable
private fun ScanModeChip(
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = if (selected) 2.dp else 0.dp,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}
