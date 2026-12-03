package com.zebra.freeformimagecapturesample1;

import static com.zebra.freeformimagecapturesample1.IntentKeys.DATAWEDGE_API_ACTION;
import static com.zebra.freeformimagecapturesample1.IntentKeys.INTENT_OUTPUT_ACTION;
import static com.zebra.freeformimagecapturesample1.IntentKeys.PROFILE_NAME;

import androidx.appcompat.app.AppCompatActivity;

import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import android.content.ContentValues;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.widget.Toast;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            registerReceiver(broadcastReceiver, filter, RECEIVER_EXPORTED);
            registerUnregisterForNotifications(true, "WORKFLOW_STATUS");
            registerUnregisterForNotifications(true, "SCANNER_STATUS");
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // Unregister BroadcastReceiver when the activity is destroyed
        unregisterReceiver(broadcastReceiver);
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

        void createProfile()
    {
        Bundle bMain = new Bundle();
        ArrayList<Bundle> bundlePluginConfig = new ArrayList<>();

        /*###### 1. Configurations for Standard BARCODE Input (Green Laser Aimer + I2of5) [Start] ######*/
        Bundle bConfigBarcode = new Bundle();
        bConfigBarcode.putString("PLUGIN_NAME", "BARCODE");
        bConfigBarcode.putString("RESET_CONFIG", "true");

        Bundle bParamsBarcode = new Bundle();
        bParamsBarcode.putString("scanner_selection", "auto");
        bParamsBarcode.putString("scanner_input_enabled", "true"); // Starts with Laser Barcode Mode ON
        bParamsBarcode.putString("decoder_i2of5", "true");         // Enable Interleaved 2 of 5
        bParamsBarcode.putString("decoder_i2of5_length1", "2");    // Allow I2of5 lengths from 2
        bParamsBarcode.putString("decoder_i2of5_length2", "55");   // up to 55 characters
        bParamsBarcode.putString("picklist", "1");                 // 1 = Hardware Picklist (Laser reticle targeting)

        bConfigBarcode.putBundle("PARAM_LIST", bParamsBarcode);
        bundlePluginConfig.add(bConfigBarcode);
        /*###### Configurations for Standard BARCODE Input [Finish] ######*/

        /*###### 2. Configurations for Intent Output [Start] ######*/
        Bundle bConfigIntent = new Bundle();
        Bundle bParamsIntent = new Bundle();
        bConfigIntent.putString("PLUGIN_NAME", "INTENT");
        bConfigIntent.putString("RESET_CONFIG", "true");
        bParamsIntent.putString("intent_output_enabled", "true");
        bParamsIntent.putString("intent_action", INTENT_OUTPUT_ACTION);
        bParamsIntent.putString("intent_category", "android.intent.category.DEFAULT");
        bParamsIntent.putInt("intent_delivery", 2); // Broadcast intent
        bParamsIntent.putString("intent_use_content_provider", "true");
        bConfigIntent.putBundle("PARAM_LIST", bParamsIntent);
        bundlePluginConfig.add(bConfigIntent);
        /*###### Configurations for Intent Output [Finish] ######*/

        bMain.putParcelableArrayList("PLUGIN_CONFIG", bundlePluginConfig);

        /*###### Associate this application to the profile ######*/
        Bundle configApplicationList = new Bundle();
        configApplicationList.putString("PACKAGE_NAME", getPackageName());
        configApplicationList.putStringArray("ACTIVITY_LIST", new String[]{"*"});
        bMain.putParcelableArray("APP_LIST", new Bundle[]{ configApplicationList });

        bMain.putString("PROFILE_NAME", PROFILE_NAME);
        bMain.putString("PROFILE_ENABLED", "true");
        bMain.putString("CONFIG_MODE", "OVERWRITE"); // OVERWRITE ensures new settings apply without clearing storage!
        bMain.putString("RESET_CONFIG", "true");

        Intent iSetConfig = new Intent();
        iSetConfig.setAction("com.symbol.datawedge.api.ACTION");
        iSetConfig.setPackage("com.symbol.datawedge");
        iSetConfig.putExtra("com.symbol.datawedge.api.SET_CONFIG", bMain);
        iSetConfig.putExtra("SEND_RESULT", "COMPLETE_RESULT");
        iSetConfig.putExtra("COMMAND_IDENTIFIER", "CREATE_PROFILE");
        this.sendBroadcast(iSetConfig);
    }

    void createProfileOLD()
    {

        Bundle bMain = new Bundle();

        Bundle bConfigWorkflow = new Bundle();
        ArrayList<Bundle> bundlePluginConfig = new ArrayList<>();

        /*###### Configurations for Workflow Input [Start] ######*/
        bConfigWorkflow.putString("PLUGIN_NAME", "WORKFLOW");
        bConfigWorkflow.putString("RESET_CONFIG", "true"); //Reset existing configurations of barcode input plugin

        bConfigWorkflow.putString("workflow_input_enabled", "true");
        bConfigWorkflow.putString("selected_workflow_name", "free_form_capture");
        bConfigWorkflow.putString("workflow_input_source", "1"); //input source 1- imager, 2- camera

        /*###### Configurations for Workflow Input [Finish] ######*/

        Bundle paramList = new Bundle();
        paramList.putString("workflow_name","free_form_capture");
        paramList.putString("workflow_input_source","1");

        Bundle paramSetContainerDecoderModule = new Bundle();
        paramSetContainerDecoderModule.putString("module","BarcodeTrackerModule");
        Bundle moduleContainerDecoderModule = new Bundle();
        moduleContainerDecoderModule.putString("session_timeout", "16000");
        moduleContainerDecoderModule.putString("illumination", "off");
        moduleContainerDecoderModule.putString("decode_and_highlight_barcodes", "3"); //1-off, 2-highlight, 3- decode and highlight

        // --- FORCE PHYSICAL LASER AIMER ---
        moduleContainerDecoderModule.putString("aimer", "on");             // Turn on the physical aimer hardware
        moduleContainerDecoderModule.putString("aimer_mode", "one_pass");   // "one_pass" or "continuous" forces hardware reticle firing
        moduleContainerDecoderModule.putString("illumination", "auto");     // Turn on auto illumination
        // ----------------------------------
        
        // --- ADD THESE LINES TO ALLOW I2OF5 DECODING ---
        moduleContainerDecoderModule.putString("decoder_i2of5", "true");

        // Highly Recommended: Change the default lengths so you aren't locked to exactly 14-digit barcodes
        moduleContainerDecoderModule.putString("decoder_i2of5_length1", "6");  // Minimum expected length (e.g. 6 digits)
        moduleContainerDecoderModule.putString("decoder_i2of5_length2", "55"); // Maximum expected length (e.g. 55 digits)
        // -----------------------------------------------
        
        paramSetContainerDecoderModule.putBundle("module_params",moduleContainerDecoderModule);

        Bundle paramSetFeedbackModule = new Bundle();
        paramSetFeedbackModule.putString("module","FeedbackModule");
        Bundle moduleParamsFeedback = new Bundle();
        moduleParamsFeedback.putString("decode_haptic_feedback", "false");
        moduleParamsFeedback.putString("decode_audio_feedback_uri", "None");
        moduleParamsFeedback.putString("volume_slider_type", "0");// 0- Ringer, 1- Music and Media, 2-Alarms, 3- Notification
        moduleParamsFeedback.putString("decoding_led_feedback", "true");
        paramSetFeedbackModule.putBundle("module_params",moduleParamsFeedback);

        ArrayList<Bundle> paramSetList = new ArrayList<>();
        paramSetList.add(paramSetContainerDecoderModule);
        paramSetList.add(paramSetFeedbackModule);

        paramList.putParcelableArrayList("workflow_params", paramSetList);

        ArrayList<Bundle> workFlowList = new ArrayList<>();
        workFlowList.add(paramList);

        bConfigWorkflow.putParcelableArrayList("PARAM_LIST", workFlowList);
        bundlePluginConfig.add(bConfigWorkflow);


        /*###### Configurations for Intent Output [Start] ######*/
        Bundle bConfigIntent = new Bundle();
        Bundle bParamsIntent = new Bundle();
        bConfigIntent.putString("PLUGIN_NAME", "INTENT");
        bConfigIntent.putString("RESET_CONFIG", "true"); //Reset existing configurations of intent output plugin
        bParamsIntent.putString("intent_output_enabled", "true"); //Enable intent output plugin
        bParamsIntent.putString("intent_action", INTENT_OUTPUT_ACTION); //Set the intent action
        bParamsIntent.putString("intent_category", "android.intent.category.DEFAULT"); //Set a category for intent
        bParamsIntent.putInt("intent_delivery", 2); // Set intent delivery mechanism, Use "0" for Start Activity, "1" for Start Service, "2" for Broadcast, "3" for start foreground service
        bParamsIntent.putString("intent_use_content_provider", "true"); //Enable content provider
        bConfigIntent.putBundle("PARAM_LIST", bParamsIntent);
        bundlePluginConfig.add(bConfigIntent);
        /*###### Configurations for Intent Output [Finish] ######*/

        //Putting the INTENT and BARCODE plugin settings to the PLUGIN_CONFIG extra
        bMain.putParcelableArrayList("PLUGIN_CONFIG", bundlePluginConfig);


        /*###### Associate this application to the profile [Start] ######*/
        Bundle configApplicationList = new Bundle();
        configApplicationList.putString("PACKAGE_NAME",getPackageName());
        configApplicationList.putStringArray("ACTIVITY_LIST", new String[]{"*"});
        bMain.putParcelableArray("APP_LIST", new Bundle[]{
                configApplicationList
        });
        /* ###### Associate this application to the profile [Finish] ######*/

        bMain.putString("PROFILE_NAME", PROFILE_NAME); //Specify the profile name
        bMain.putString("PROFILE_ENABLED", "true"); //Enable the profile
        bMain.putString("CONFIG_MODE", "CREATE_IF_NOT_EXIST");
        bMain.putString("RESET_CONFIG", "true");

        Intent iSetConfig = new Intent();

        iSetConfig.setAction("com.symbol.datawedge.api.ACTION");
        iSetConfig.setPackage("com.symbol.datawedge");
        iSetConfig.putExtra("com.symbol.datawedge.api.SET_CONFIG", bMain);
        iSetConfig.putExtra("SEND_RESULT", "COMPLETE_RESULT");
        iSetConfig.putExtra("COMMAND_IDENTIFIER",
                "CREATE_PROFILE");

        this.sendBroadcast(iSetConfig);
    }

    private void deleteProfile()
    {
        Intent i = new Intent();
        i.setAction(IntentKeys.DATAWEDGE_API_ACTION);
        i.setPackage(IntentKeys.DATAWEDGE_PACKAGE);
        i.putExtra(IntentKeys.EXTRA_DELETE_PROFILE, IntentKeys.PROFILE_NAME);
        sendBroadcast(i);
    }
    private void queryProfileList()
    {
        Intent i = new Intent();
        i.setAction(IntentKeys.DATAWEDGE_API_ACTION);
        i.setPackage(IntentKeys.DATAWEDGE_PACKAGE);
        i.putExtra(IntentKeys.EXTRA_GET_PROFILES_LIST, "");
        sendBroadcast(i);
    }

    public void btnOnClickCreateProfile(View view)
    {
        createProfile();
    }

    public void btnOnClickClearScannedData(View view)
    {
        layoutRegion.removeAllViews();
    }

    public void btnOnClickScan(View view)
    {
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

            /* ###### Processing queried profile list [Start] ###### */
            if (intent.hasExtra(IntentKeys.EXTRA_RESULT_GET_PROFILES_LIST)) {
                String[] profilesList = extras.getStringArray(IntentKeys.EXTRA_RESULT_GET_PROFILES_LIST);
                List<String> arrProfileList = Arrays.asList(profilesList);

                if (arrProfileList.contains(PROFILE_NAME)) {
                    updateProfileStatus("Profile already exists, not creating the profile");
                } else {
                    updateProfileStatus("Profile does not exist. Creating the profile..");
                    createProfile();
                }
            }
            /* ###### Processing queried profile list [Finish] ###### */

            /* ###### Processing the result of CREATE_PROFILE [Start] ###### */
            else if (extras != null && extras.containsKey(IntentKeys.COMMAND_IDENTIFIER_EXTRA)) {
                if (extras.getString(IntentKeys.COMMAND_IDENTIFIER_EXTRA)
                        .equalsIgnoreCase(IntentKeys.COMMAND_IDENTIFIER_CREATE_PROFILE)) {
                    ArrayList<Bundle> result_list = (ArrayList<Bundle>) extras.get("RESULT_LIST");
                    if (result_list != null && result_list.size() > 0) {
                        boolean allSuccess = true;
                        String resultInfo = "";
                        for (Bundle result : result_list) {
                            if (result.getString("RESULT").equalsIgnoreCase(IntentKeys.INTENT_RESULT_CODE_FAILURE)) {
                                allSuccess = false;
                                resultInfo = "Module: " + result.getString("MODULE") + "\n";
                                resultInfo += "Result code: " + result.getString("RESULT_CODE") + "\n";
                                if (result.containsKey("SUB_RESULT_CODE"))
                                    resultInfo += "\tSub Result code: " + result.getString("SUB_RESULT_CODE") + "\n";
                                break;
                            } else {
                                resultInfo = "Module: " + result.getString("MODULE") + "\n";
                                resultInfo += "Result: " + result.getString("RESULT") + "\n";
                            }
                        }
                        if (allSuccess) {
                            updateProfileStatus("Profile created successfully");
                        } else {
                            updateProfileStatus("Profile creation failed!\n\n" + resultInfo);
                            deleteProfile();
                        }
                    }
                }
            }
            /* ###### Processing the result of CREATE_PROFILE [End] ###### */

            /* ###### Processing the result of NOTIFICATION_ACTION [Start] ###### */
            else if (action != null && action.equals(IntentKeys.NOTIFICATION_ACTION)) {
                if (intent.hasExtra(IntentKeys.NOTIFICATION)) {
                    Bundle b = intent.getBundleExtra(IntentKeys.NOTIFICATION);
                    String NOTIFICATION_TYPE = b != null ? b.getString("NOTIFICATION_TYPE") : null;
                    if (NOTIFICATION_TYPE != null) {
                        switch (NOTIFICATION_TYPE) {
                            case IntentKeys.NOTIFICATION_TYPE_WORKFLOW_STATUS:
                                String status = b.getString("STATUS");
                                updateWorkflowStatus(status);
                                break;
                        }
                    }
                }
            }

            /* ###### Handling Scanned Barcode and Captured Image [MODIFIED] ###### */
            else if (action != null && action.equalsIgnoreCase(INTENT_OUTPUT_ACTION)) {
                // 1. Check for standard Barcode scan (Stage 1: Green Laser Aimer)
                String standardBarcode = intent.getStringExtra("com.symbol.datawedge.data_string");
                String symbology = intent.getStringExtra("com.symbol.datawedge.label_type");

                if (standardBarcode != null) {
                    lastScannedBarcode = standardBarcode.replaceAll("[^a-zA-Z0-9_-]", "");
                    showBarcodeInUI(standardBarcode, symbology);
                    updateProfileStatus("Scanned [" + symbology + "]: " + standardBarcode + "\nSwitching to Image Capture... Pull trigger for photo.");
                    
                    // Switch TC701 to Image Capture mode
                    switchToImageCaptureMode();
                    return;
                }

                // 2. Check for Workflow Image/Data (Stage 2: Photo Capture)
                if (intent.hasExtra(IntentKeys.DATA_TAG)) {
                    String jsonData = intent.getStringExtra(IntentKeys.DATA_TAG);
                    try {
                        JSONArray jsonArray = new JSONArray(jsonData);
                        for (int i = 0; i < jsonArray.length(); i++) {
                            JSONObject jsonObject = jsonArray.getJSONObject(i);
                            if (jsonObject.has(IntentKeys.STRING_DATA_KEY)) {
                                String barcodeVal = jsonObject.getString(IntentKeys.STRING_DATA_KEY);
                                String symbologyVal = jsonObject.optString("barcodetype", "Barcode");
                                showBarcodeInUI(barcodeVal, symbologyVal);
                            } else if (jsonObject.has("uri")) {
                                String uri = jsonObject.getString("uri");
                                outputImageData(uri, jsonObject);
                            }
                        }
                    } catch (Exception ex) {
                        Log.e(TAG, "Error receiving data: " + ex.getMessage());
                    }
                }
            }
        }
    };



    //Output the decode data
    private void outputDecodeData(JSONArray array) throws JSONException {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                layoutRegion.removeAllViews();

                for (int i = 0; i < array.length(); i++) {
                    try {
                        JSONObject jsonObject = array.getJSONObject(i);
                        String stringData = jsonObject.optString("string_data", null);

                        if(stringData != null) {
                            String groupID = jsonObject.optString("group_id", "N/A");
                            String barcodeType = jsonObject.optString("barcodetype", "N/A");
                            int dataSize = jsonObject.optInt("data_size", 0);

                            View barcodeItemView = LayoutInflater.from(MainActivity.this).inflate(R.layout.item_barcode_data, layoutRegion, false);

                            TextView tvID = barcodeItemView.findViewById(R.id.tvID);
                            tvID.setText("Group ID: " + groupID);

                            TextView tvData = barcodeItemView.findViewById(R.id.tvData);
                            tvData.setText("Data: " + stringData);

                            TextView tvBarcodeType = barcodeItemView.findViewById(R.id.tvBarcodeType);
                            tvBarcodeType.setText("Barcode Type: " + barcodeType);

                            TextView tvDataSize = barcodeItemView.findViewById(R.id.tvDataSize);
                            tvDataSize.setText("Data Size: " + dataSize);

                            layoutRegion.addView(barcodeItemView);
                        }

                    } catch (JSONException e) {
                        e.printStackTrace();
                    }
                }
            }
        });
    }

    //Display the captured image
    @SuppressLint("Range")
    private synchronized void outputImageData (String uri, JSONObject jsonObject) throws IOException, JSONException {
        Cursor cursor = null;
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            cursor = getContentResolver().query(Uri.parse(uri), null, null, null);
        }
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        if (cursor != null) {
            cursor.moveToFirst();
            baos.write(cursor.getBlob(cursor.getColumnIndex(IntentKeys.RAW_DATA)));
            String nextURI = cursor.getString(cursor.getColumnIndex(IntentKeys.DATA_NEXT_URI));
            while (nextURI != null && !nextURI.isEmpty()) {
                Cursor cursorNextData = null;
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    cursorNextData = getContentResolver().query(Uri.parse(nextURI),
                            null, null, null);
                }
                if (cursorNextData != null) {
                    cursorNextData.moveToFirst();
                    baos.write(cursorNextData.getBlob(cursorNextData.getColumnIndex(IntentKeys.RAW_DATA)));
                    nextURI = cursorNextData.getString(cursorNextData.getColumnIndex(IntentKeys.DATA_NEXT_URI));


                    cursorNextData.close();
                }

            }
            cursor.close();
        }

        int width = 0;
        int height = 0;
        int stride = 0;
        int orientation = 0;
        String imageFormat = "";

        width = jsonObject.getInt(IntentKeys.IMAGE_WIDTH);
        height = jsonObject.getInt(IntentKeys.IMAGE_HEIGHT);
        stride = jsonObject.getInt(IntentKeys.STRIDE);
        orientation = jsonObject.getInt(IntentKeys.ORIENTATION);
        imageFormat = jsonObject.getString(IntentKeys.IMAGE_FORMAT);

        Bitmap bitmap = ImageProcessing.getInstance().getBitmap(baos.toByteArray(), imageFormat, orientation, stride, width, height);

        final ImageView img = new ImageView(getApplicationContext());
        img.setImageBitmap(bitmap);
        saveCapturedImage(bitmap); // <-- Saves the image automatically on every capture
        switchToLaserBarcodeMode(); // <-- Restores Green Laser Aimer for the next barcode!
        showInUI(null, img);
    }

    private void showInUI(final TextView textView, final ImageView imageView)
    {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {

                if(textView != null)
                    layoutRegion.addView(textView);

                if(imageView != null)
                    layoutRegion.addView(imageView);
            }
        });
    }

    void updateWorkflowStatus(final String status)
    {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                txtWorkflowStatus.setText("Workflow Status: " + status);
            }
        });
    }

    void updateProfileStatus(final String status)
    {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                txtProfileStatus.setText("Profile Status: " + status);
            }
        });
    }

        // Switches TC701 to Free-Form Image Capture mode after a barcode is scanned
    private void switchToImageCaptureMode() {
        Bundle bMain = new Bundle();
        ArrayList<Bundle> bundlePluginConfig = new ArrayList<>();

        // 1. Disable BARCODE input
        Bundle bConfigBarcode = new Bundle();
        bConfigBarcode.putString("PLUGIN_NAME", "BARCODE");
        bConfigBarcode.putString("RESET_CONFIG", "false");
        Bundle bParamsBarcode = new Bundle();
        bParamsBarcode.putString("scanner_input_enabled", "false");
        bConfigBarcode.putBundle("PARAM_LIST", bParamsBarcode);
        bundlePluginConfig.add(bConfigBarcode);

        // 2. Enable WORKFLOW input
        Bundle bConfigWorkflow = new Bundle();
        bConfigWorkflow.putString("PLUGIN_NAME", "WORKFLOW");
        bConfigWorkflow.putString("RESET_CONFIG", "true");
        bConfigWorkflow.putString("workflow_input_enabled", "true");
        bConfigWorkflow.putString("selected_workflow_name", "free_form_capture");
        bConfigWorkflow.putString("workflow_input_source", "1"); // 1 = Imager (AC670)

        Bundle paramList = new Bundle();
        paramList.putString("workflow_name", "free_form_capture");
        paramList.putString("workflow_input_source", "1");

        Bundle paramSetContainerDecoderModule = new Bundle();
        paramSetContainerDecoderModule.putString("module", "BarcodeTrackerModule");
        Bundle moduleContainerDecoderModule = new Bundle();
        moduleContainerDecoderModule.putString("session_timeout", "16000");
        moduleContainerDecoderModule.putString("illumination", "off");
        moduleContainerDecoderModule.putString("decode_and_highlight_barcodes", "3");
        paramSetContainerDecoderModule.putBundle("module_params", moduleContainerDecoderModule);

        ArrayList<Bundle> paramSetList = new ArrayList<>();
        paramSetList.add(paramSetContainerDecoderModule);
        paramList.putParcelableArrayList("workflow_params", paramSetList);

        ArrayList<Bundle> workFlowList = new ArrayList<>();
        workFlowList.add(paramList);
        bConfigWorkflow.putParcelableArrayList("PARAM_LIST", workFlowList);
        bundlePluginConfig.add(bConfigWorkflow);

        bMain.putParcelableArrayList("PLUGIN_CONFIG", bundlePluginConfig);
        bMain.putString("PROFILE_NAME", PROFILE_NAME);
        bMain.putString("PROFILE_ENABLED", "true");
        bMain.putString("CONFIG_MODE", "UPDATE");

        Intent iSetConfig = new Intent();
        iSetConfig.setAction("com.symbol.datawedge.api.ACTION");
        iSetConfig.setPackage("com.symbol.datawedge");
        iSetConfig.putExtra("com.symbol.datawedge.api.SET_CONFIG", bMain);
        sendBroadcast(iSetConfig);

        runOnUiThread(() -> Toast.makeText(
                MainActivity.this,
                "Barcode Scanned (" + lastScannedBarcode + ")! Pull trigger to capture photo.",
                Toast.LENGTH_SHORT
        ).show());
    }

    // Switches TC701 back to Standard Barcode Mode (Green Laser Aimer ON + I2of5) after photo is saved
    private void switchToLaserBarcodeMode() {
        Bundle bMain = new Bundle();
        ArrayList<Bundle> bundlePluginConfig = new ArrayList<>();

        // 1. Disable WORKFLOW input
        Bundle bConfigWorkflow = new Bundle();
        bConfigWorkflow.putString("PLUGIN_NAME", "WORKFLOW");
        bConfigWorkflow.putString("RESET_CONFIG", "false");
        Bundle bParamsWorkflow = new Bundle();
        bParamsWorkflow.putString("workflow_input_enabled", "false");
        bConfigWorkflow.putBundle("PARAM_LIST", bParamsWorkflow);
        bundlePluginConfig.add(bConfigWorkflow);

        // 2. Enable BARCODE input
        Bundle bConfigBarcode = new Bundle();
        bConfigBarcode.putString("PLUGIN_NAME", "BARCODE");
        bConfigBarcode.putString("RESET_CONFIG", "false");

        Bundle bParamsBarcode = new Bundle();
        bParamsBarcode.putString("scanner_selection", "auto");
        bParamsBarcode.putString("scanner_input_enabled", "true");
        bParamsBarcode.putString("decoder_i2of5", "true");
        bParamsBarcode.putString("decoder_i2of5_length1", "2");
        bParamsBarcode.putString("decoder_i2of5_length2", "55");
        bParamsBarcode.putString("picklist", "1");

        bConfigBarcode.putBundle("PARAM_LIST", bParamsBarcode);
        bundlePluginConfig.add(bConfigBarcode);

        bMain.putParcelableArrayList("PLUGIN_CONFIG", bundlePluginConfig);
        bMain.putString("PROFILE_NAME", PROFILE_NAME);
        bMain.putString("PROFILE_ENABLED", "true");
        bMain.putString("CONFIG_MODE", "UPDATE");

        Intent iSetConfig = new Intent();
        iSetConfig.setAction("com.symbol.datawedge.api.ACTION");
        iSetConfig.setPackage("com.symbol.datawedge");
        iSetConfig.putExtra("com.symbol.datawedge.api.SET_CONFIG", bMain);
        sendBroadcast(iSetConfig);
    }

    
    private void saveCapturedImage(Bitmap bitmap) {
        if (bitmap == null) return;

        String timeStamp = new SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(new Date());
        String fileName = "Scan_" + lastScannedBarcode + "_" + timeStamp + ".jpg";

        try {
            OutputStream fos = null;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentValues values = new ContentValues();
                values.put(MediaStore.Images.Media.DISPLAY_NAME, fileName);
                values.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
                values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/FreeFormCaptures");
                values.put(MediaStore.Images.Media.IS_PENDING, 1);

                android.net.Uri collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
                android.net.Uri imageUri = getContentResolver().insert(collection, values);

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



