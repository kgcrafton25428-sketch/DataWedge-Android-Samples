package com.zebra.freeformimagecapturesample1;

import static com.zebra.freeformimagecapturesample1.IntentKeys.DATAWEDGE_API_ACTION;
import static com.zebra.freeformimagecapturesample1.IntentKeys.INTENT_OUTPUT_ACTION;
import static com.zebra.freeformimagecapturesample1.IntentKeys.PROFILE_NAME;

import androidx.appcompat.app.AppCompatActivity;

import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private String lastScannedBarcode = "NoBarcode";
    TextView txtWorkflowStatus, txtProfileStatus = null;
    LinearLayout layoutRegion = null;
    Button btnClear;

    private final String TAG = MainActivity.class.getCanonicalName();

    @SuppressLint("MissingInflatedId")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        txtWorkflowStatus = findViewById(R.id.txtStatus);
        txtProfileStatus = findViewById(R.id.txtProfileStatus);
        btnClear = findViewById(R.id.btnClear);
        layoutRegion = findViewById(R.id.layoutRegions);

        registerReceivers();
    }

    private void registerReceivers() {
        IntentFilter filter = new IntentFilter();
        filter.addAction(IntentKeys.RESULT_ACTION);
        filter.addAction(IntentKeys.NOTIFICATION_ACTION);
        filter.addAction(INTENT_OUTPUT_ACTION);
        filter.addCategory(Intent.CATEGORY_DEFAULT);

        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(broadcastReceiver, filter, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(broadcastReceiver, filter);
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            registerUnregisterForNotifications(true, "WORKFLOW_STATUS");
            registerUnregisterForNotifications(true, "SCANNER_STATUS");
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try {
            unregisterReceiver(broadcastReceiver);
        } catch (Exception ignored) {}
    }

    @Override
    protected void onPause() {
        super.onPause();
        registerUnregisterForNotifications(false, IntentKeys.NOTIFICATION_TYPE_WORKFLOW_STATUS);
    }

    @Override
    protected void onResume() {
        super.onResume();
        queryProfileList();
        registerUnregisterForNotifications(true, IntentKeys.NOTIFICATION_TYPE_WORKFLOW_STATUS);
    }

    void registerUnregisterForNotifications(boolean register, String type) {
        Bundle b = new Bundle();
        b.putString(IntentKeys.DATAWEDGE_API_NAME, getPackageName());
        b.putString(IntentKeys.NOTIFICATION_TYPE, type);
        Intent i = new Intent();
        i.putExtra("APPLICATION_PACKAGE", getPackageName());
        i.setAction(DATAWEDGE_API_ACTION);
        i.setPackage(IntentKeys.DATAWEDGE_PACKAGE);

        if (register)
            i.putExtra(IntentKeys.REGISTER_NOTIFICATION, b);
        else
            i.putExtra(IntentKeys.UNREGISTER_NOTIFICATION, b);

        this.sendBroadcast(i);
    }

    /**
     * Configures DataWedge for AC670 Imager 1-Trigger Scan and Snap + Interleaved 2 of 5
     * Zero Android Camera API usage -- all images come strictly from the AC670 Scan Engine.
     */
    void createProfile() {
        updateProfileStatus("Configuring AC670 Scan & Snap Profile...");
        Bundle bMain = new Bundle();

        /*###### 1. BARCODE Plugin: AC670 Green Laser + Illumination + I2of5 + Scan & Snap ######*/
        Bundle bConfigBarcode = new Bundle();
        bConfigBarcode.putString("PLUGIN_NAME", "BARCODE");
        bConfigBarcode.putString("RESET_CONFIG", "true");

        Bundle bParamsBarcode = new Bundle();
        bParamsBarcode.putString("scanner_selection", "auto");
        bParamsBarcode.putString("scanner_input_enabled", "true");
        bParamsBarcode.putString("decoder_i2of5", "true");
        bParamsBarcode.putString("decoder_i2of5_length1", "2");
        bParamsBarcode.putString("decoder_i2of5_length2", "55");
        bParamsBarcode.putString("aim_mode", "on");                 // AC670 Green Laser Aimer ON
        bParamsBarcode.putString("illumination_mode", "auto");      // AC670 White LED Illumination Auto
        bParamsBarcode.putString("image_capture_mode", "1");        // 1 = Capture Imager Frame on Barcode Decode (Scan & Snap)
        bParamsBarcode.putString("scan_and_snap", "true");          // Enable Scan & Snap on AC670 (DW 15.0.90+)
        bConfigBarcode.putBundle("PARAM_LIST", bParamsBarcode);

        /*###### 2. INTENT Output Plugin (Broadcast + Content Provider for AC670 Image Data) ######*/
        Bundle bConfigIntent = new Bundle();
        bConfigIntent.putString("PLUGIN_NAME", "INTENT");
        bConfigIntent.putString("RESET_CONFIG", "true");

        Bundle bParamsIntent = new Bundle();
        bParamsIntent.putString("intent_output_enabled", "true");
        bParamsIntent.putString("intent_action", INTENT_OUTPUT_ACTION);
        bParamsIntent.putString("intent_category", "android.intent.category.DEFAULT");
        bParamsIntent.putString("intent_delivery", "2");            // Must be String "2" for Broadcast Intent
        bParamsIntent.putString("intent_use_content_provider", "true"); // Required for AC670 imager bitmap transfer
        bConfigIntent.putBundle("PARAM_LIST", bParamsIntent);

        /*###### 3. KEYSTROKE Output Plugin (Explicitly Disabled) ######*/
        Bundle bConfigKeystroke = new Bundle();
        bConfigKeystroke.putString("PLUGIN_NAME", "KEYSTROKE");
        bConfigKeystroke.putString("RESET_CONFIG", "true");

        Bundle bParamsKeystroke = new Bundle();
        bParamsKeystroke.putString("keystroke_output_enabled", "false");
        bConfigKeystroke.putBundle("PARAM_LIST", bParamsKeystroke);

        /* Assemble Plugin Configurations */
        ArrayList<Bundle> pluginConfigsList = new ArrayList<>();
        pluginConfigsList.add(bConfigBarcode);
        pluginConfigsList.add(bConfigIntent);
        pluginConfigsList.add(bConfigKeystroke);
        bMain.putParcelableArrayList("PLUGIN_CONFIG", pluginConfigsList);

        /* Associate this Application to the Profile */
        Bundle configApplicationList = new Bundle();
        configApplicationList.putString("PACKAGE_NAME", getPackageName());
        configApplicationList.putStringArray("ACTIVITY_LIST", new String[]{"*"});
        bMain.putParcelableArray("APP_LIST", new Bundle[]{configApplicationList});

        bMain.putString("PROFILE_NAME", PROFILE_NAME);
        bMain.putString("PROFILE_ENABLED", "true");
        bMain.putString("CONFIG_MODE", "CREATE_IF_NOT_EXIST");
        bMain.putString("RESET_CONFIG", "true");

        Intent iSetConfig = new Intent();
        iSetConfig.setAction("com.symbol.datawedge.api.ACTION");
        iSetConfig.setPackage("com.symbol.datawedge");
        iSetConfig.putExtra("com.symbol.datawedge.api.SET_CONFIG", bMain);
        iSetConfig.putExtra("SEND_RESULT", "COMPLETE_RESULT");
        iSetConfig.putExtra("COMMAND_IDENTIFIER", "CREATE_PROFILE");
        this.sendBroadcast(iSetConfig);
    }

    /**
     * DataWedge 15.0+ REQUEST_FRAME API: Requests the current frame directly from the AC670 Imager.
     */
    private void requestImagerFrame() {
        Intent i = new Intent();
        i.setAction("com.symbol.datawedge.api.ACTION");
        i.setPackage("com.symbol.datawedge");
        i.putExtra("com.symbol.datawedge.api.REQUEST_FRAME", "");
        sendBroadcast(i);
    }

    private void deleteProfile() {
        Intent i = new Intent();
        i.setAction(IntentKeys.DATAWEDGE_API_ACTION);
        i.setPackage(IntentKeys.DATAWEDGE_PACKAGE);
        i.putExtra(IntentKeys.EXTRA_DELETE_PROFILE, IntentKeys.PROFILE_NAME);
        sendBroadcast(i);
    }

    private void queryProfileList() {
        Intent i = new Intent();
        i.setAction(IntentKeys.DATAWEDGE_API_ACTION);
        i.setPackage(IntentKeys.DATAWEDGE_PACKAGE);
        i.putExtra(IntentKeys.EXTRA_GET_PROFILES_LIST, "");
        sendBroadcast(i);
    }

    public void btnOnClickCreateProfile(View view) {
        createProfile();
    }

    public void btnOnClickClearScannedData(View view) {
        layoutRegion.removeAllViews();
    }

    public void btnOnClickScan(View view) {
        Intent i = new Intent();
        i.setPackage(IntentKeys.DATAWEDGE_PACKAGE);
        i.setAction(DATAWEDGE_API_ACTION);
        i.putExtra(IntentKeys.EXTRA_SOFT_SCAN_TRIGGER, "TOGGLE_SCANNING");
        this.sendBroadcast(i);
    }

    BroadcastReceiver broadcastReceiver = new BroadcastReceiver() {
        @SuppressLint("Range")
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            Bundle extras = intent.getExtras();

            /* ###### 1. Processing queried profile list ###### */
            if (intent.hasExtra(IntentKeys.EXTRA_RESULT_GET_PROFILES_LIST)) {
                String[] profilesList = extras.getStringArray(IntentKeys.EXTRA_RESULT_GET_PROFILES_LIST);
                List<String> arrProfileList = Arrays.asList(profilesList);
                if (arrProfileList.contains(PROFILE_NAME)) {
                    updateProfileStatus("Profile exists. Updating AC670 Scan & Snap config...");
                    createProfile();
                } else {
                    updateProfileStatus("Creating AC670 Scan & Snap profile...");
                    createProfile();
                }
            }

            /* ###### 2. Processing the result of CREATE_PROFILE ###### */
            else if (extras != null && extras.containsKey(IntentKeys.COMMAND_IDENTIFIER_EXTRA)) {
                if (extras.getString(IntentKeys.COMMAND_IDENTIFIER_EXTRA)
                        .equalsIgnoreCase(IntentKeys.COMMAND_IDENTIFIER_CREATE_PROFILE)) {
                    updateProfileStatus("AC670 Scan & Snap Profile Ready!");
                }
            }

            /* ###### 3. Processing Notification Status ###### */
            else if (action != null && action.equals(IntentKeys.NOTIFICATION_ACTION)) {
                if (intent.hasExtra(IntentKeys.NOTIFICATION)) {
                    Bundle b = intent.getBundleExtra(IntentKeys.NOTIFICATION);
                    String NOTIFICATION_TYPE = b != null ? b.getString("NOTIFICATION_TYPE") : null;
                    if (NOTIFICATION_TYPE != null && IntentKeys.NOTIFICATION_TYPE_WORKFLOW_STATUS.equals(NOTIFICATION_TYPE)) {
                        String status = b.getString("STATUS");
                        updateWorkflowStatus(status);
                    }
                }
            }

            /* ###### 4. Handling AC670 Decoded Barcode & Imager Photo ###### */
            else if (action != null && action.equalsIgnoreCase(INTENT_OUTPUT_ACTION)) {
                boolean imageFoundInPayload = false;

                // A. Check for standard Barcode String extra (com.symbol.datawedge.data_string)
                String standardBarcode = intent.getStringExtra("com.symbol.datawedge.data_string");
                String symbology = intent.getStringExtra("com.symbol.datawedge.label_type");
                if (standardBarcode != null && !standardBarcode.isEmpty()) {
                    lastScannedBarcode = standardBarcode.replaceAll("[^a-zA-Z0-9_-]", "");
                    showBarcodeInUI(standardBarcode, symbology != null ? symbology : "Barcode");
                    updateProfileStatus("AC670 Decoded: " + standardBarcode);
                }

                // B. Check for JSON array payload (com.symbol.datawedge.data) from AC670 Imager / Scan & Snap
                if (intent.hasExtra(IntentKeys.DATA_TAG)) {
                    String jsonData = intent.getStringExtra(IntentKeys.DATA_TAG);
                    try {
                        JSONArray jsonArray = new JSONArray(jsonData);
                        for (int i = 0; i < jsonArray.length(); i++) {
                            JSONObject jsonObject = jsonArray.getJSONObject(i);
                            if (jsonObject.has(IntentKeys.STRING_DATA_KEY)) {
                                String barcodeVal = jsonObject.getString(IntentKeys.STRING_DATA_KEY);
                                String symbologyVal = jsonObject.optString("barcodetype", "Barcode");
                                lastScannedBarcode = barcodeVal.replaceAll("[^a-zA-Z0-9_-]", "");
                                showBarcodeInUI(barcodeVal, symbologyVal);
                            } else if (jsonObject.has("uri")) {
                                imageFoundInPayload = true;
                                String uri = jsonObject.getString("uri");
                                outputImageData(uri, jsonObject);
                            }
                        }
                    } catch (Exception ex) {
                        Log.e(TAG, "Error receiving AC670 data: " + ex.getMessage());
                    }
                }

                // C. Check for direct AC670 Image URI extra (Scan & Snap / Barcode Image Capture)
                if (!imageFoundInPayload && extras != null) {
                    for (String key : extras.keySet()) {
                        Object val = extras.get(key);
                        if (val instanceof String && ((String) val).startsWith("content://com.symbol.datawedge")) {
                            imageFoundInPayload = true;
                            outputRawUriImage((String) val);
                            break;
                        }
                    }
                }

                // D. If barcode decoded but AC670 frame wasn't attached yet, request frame from AC670
                if (!imageFoundInPayload && standardBarcode != null) {
                    requestImagerFrame();
                }
            }
        }
    };

    // Display the captured AC670 image (with JSON metadata)
    @SuppressLint("Range")
    private synchronized void outputImageData(String uri, JSONObject jsonObject) throws IOException, JSONException {
        Cursor cursor = null;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            cursor = getContentResolver().query(Uri.parse(uri), null, null, null);
        }
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        if (cursor != null) {
            cursor.moveToFirst();
            baos.write(cursor.getBlob(cursor.getColumnIndex(IntentKeys.RAW_DATA)));
            String nextURI = cursor.getString(cursor.getColumnIndex(IntentKeys.DATA_NEXT_URI));
            while (nextURI != null && !nextURI.isEmpty()) {
                Cursor cursorNextData = null;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    cursorNextData = getContentResolver().query(Uri.parse(nextURI), null, null, null);
                }
                if (cursorNextData != null) {
                    cursorNextData.moveToFirst();
                    baos.write(cursorNextData.getBlob(cursorNextData.getColumnIndex(IntentKeys.RAW_DATA)));
                    nextURI = cursorNextData.getString(cursorNextData.getColumnIndex(IntentKeys.DATA_NEXT_URI));
                    cursorNextData.close();
                } else {
                    break;
                }
            }
            cursor.close();
        }

        byte[] rawBytes = baos.toByteArray();
        Bitmap bitmap = null;

        if (jsonObject != null && jsonObject.has(IntentKeys.IMAGE_WIDTH)) {
            int width = jsonObject.getInt(IntentKeys.IMAGE_WIDTH);
            int height = jsonObject.getInt(IntentKeys.IMAGE_HEIGHT);
            int stride = jsonObject.getInt(IntentKeys.STRIDE);
            int orientation = jsonObject.getInt(IntentKeys.ORIENTATION);
            String imageFormat = jsonObject.getString(IntentKeys.IMAGE_FORMAT);
            bitmap = ImageProcessing.getInstance().getBitmap(rawBytes, imageFormat, orientation, stride, width, height);
        } else {
            bitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.length);
        }

        if (bitmap != null) {
            final ImageView img = new ImageView(getApplicationContext());
            img.setAdjustViewBounds(true);
            img.setImageBitmap(bitmap);
            saveCapturedImage(bitmap);
            showInUI(null, img);
            updateProfileStatus("AC670 Barcode + Image Captured!");
        }
    }

    // Fallback helper if DataWedge delivers a direct ContentProvider URI without JSON wrapper
    @SuppressLint("Range")
    private void outputRawUriImage(String uri) {
        try {
            outputImageData(uri, null);
        } catch (Exception e) {
            Log.e(TAG, "Error reading raw AC670 URI: " + e.getMessage());
        }
    }

    private void showInUI(final TextView textView, final ImageView imageView) {
        runOnUiThread(() -> {
            if (textView != null)
                layoutRegion.addView(textView);
            if (imageView != null)
                layoutRegion.addView(imageView);
        });
    }

    void updateWorkflowStatus(final String status) {
        runOnUiThread(() -> txtWorkflowStatus.setText("Workflow Status: " + status));
    }

    void updateProfileStatus(final String status) {
        runOnUiThread(() -> txtProfileStatus.setText("Profile Status: " + status));
    }

    private void saveCapturedImage(Bitmap bitmap) {
        if (bitmap == null) return;
        String timeStamp = new SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(new Date());
        String fileName = "AC670_" + lastScannedBarcode + "_" + timeStamp + ".jpg";
        try {
            OutputStream fos = null;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentValues values = new ContentValues();
                values.put(MediaStore.Images.Media.DISPLAY_NAME, fileName);
                values.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
                values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/FreeFormCaptures");
                values.put(MediaStore.Images.Media.IS_PENDING, 1);
                Uri collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
                Uri imageUri = getContentResolver().insert(collection, values);
                if (imageUri != null) {
                    fos = getContentResolver().openOutputStream(imageUri);
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 95, fos);
                    if (fos != null) fos.close();
                    values.clear();
                    values.put(MediaStore.Images.Media.IS_PENDING, 0);
                    getContentResolver().update(imageUri, values, null, null);
                }
            } else {
                File storageDir = new File(getExternalFilesDir(Environment.DIRECTORY_PICTURES), "FreeFormCaptures");
                if (!storageDir.exists()) storageDir.mkdirs();
                File imageFile = new File(storageDir, fileName);
                fos = new FileOutputStream(imageFile);
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, fos);
                fos.flush();
                fos.close();
            }
            runOnUiThread(() -> Toast.makeText(
                    MainActivity.this,
                    "Saved: Pictures/FreeFormCaptures/" + fileName,
                    Toast.LENGTH_SHORT
            ).show());
        } catch (Exception e) {
            e.printStackTrace();
            runOnUiThread(() -> Toast.makeText(
                    MainActivity.this,
                    "Failed to save image: " + e.getMessage(),
                    Toast.LENGTH_LONG
            ).show());
        }
    }

    private void showBarcodeInUI(String barcode, String symbology) {
        runOnUiThread(() -> {
            layoutRegion.removeAllViews();
            TextView tv = new TextView(MainActivity.this);
            tv.setTextSize(18);
            tv.setText("Scanned Barcode (" + symbology + "):\n" + barcode);
            layoutRegion.addView(tv);
        });
    }
}


