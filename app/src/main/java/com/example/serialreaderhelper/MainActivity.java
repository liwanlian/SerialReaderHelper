package com.example.serialreaderhelper;

import androidx.appcompat.app.AppCompatActivity;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.text.TextUtils;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends AppCompatActivity {

    private TextView tvCardStatus;
    private TextView tvCardNumber;
    private Button btnStartRead;
    private Button btnStopRead;

    private SerialHelper mSerialHelper;
    private boolean isReading = false;
    private static final int MSG_UPDATE_CARD_STATUS = 1;
    private static final int MSG_UPDATE_CARD_NUMBER = 2;
    private static final int MSG_ERROR = 3;
    private static final int MSG_TIMEOUT = 4;

    private Handler mHandler = new Handler(Looper.getMainLooper()) {
        @Override
        public void handleMessage(Message msg) {
            super.handleMessage(msg);
            switch (msg.what) {
                case MSG_UPDATE_CARD_STATUS:
                    tvCardStatus.setText((String) msg.obj);
                    tvCardNumber.setText("- - - - - - - -");
                    break;
                case MSG_UPDATE_CARD_NUMBER:
                    tvCardNumber.setText((String) msg.obj);
                    break;
                case MSG_ERROR:
                    Toast.makeText(MainActivity.this, (String) msg.obj, Toast.LENGTH_SHORT).show();
                    break;
                case MSG_TIMEOUT:
                    tvCardStatus.setText("等待卡片...");
                    // 超时后可以重新发送命令或做其他处理
                    if (isReading && sendStatus == 0) {
                        // 重新发送打开卡射频指令
                        byte[] openRfCmd = ByteUtil.hexStringToBytes("55aa0300F1000200");
                        Log.e("lll", "超时后重新发送打开卡射频指令");
                        mSerialHelper.send(openRfCmd);
                    }
                    break;
                default:break;
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        initView();
        initSerialHelper();
        setListeners();
    }

    private void initView() {
        tvCardStatus = findViewById(R.id.tv_card_status);
        tvCardNumber = findViewById(R.id.tv_card_number);
        btnStartRead = findViewById(R.id.btn_start_read);
        btnStopRead = findViewById(R.id.btn_stop_read);
    }

    private void initSerialHelper() {
        mSerialHelper = new SerialHelper() {
            @Override
            protected void onDataReceived(final byte[] buffer, int size) {
                final String hexString = ByteUtil.bytesToHexString(buffer, size);
                // 解析收到的数据
                parseResponse(hexString);
            }
            
            @Override
            protected void onTimeout() {
                Log.e("lll", "串口通信超时");
                mHandler.sendEmptyMessage(MSG_TIMEOUT);
            }
        };
        
        // 设置默认超时时间为3秒
        mSerialHelper.setTimeoutMillis(3000);
        mSerialHelper.setTimeoutEnabled(true);
    }

    private void setListeners() {
        btnStartRead.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startReadCard();
            }
        });

        btnStopRead.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stopReadCard();
            }
        });
    }

    private int sendStatus = -1;

    private void startReadCard() {
        try {
            // 打开串口
            mSerialHelper.open();
            isReading = true;
            btnStartRead.setEnabled(false);
            btnStopRead.setEnabled(true);
            tvCardStatus.setText("等待卡片...");

            // 开始读取卡片
            new Thread(new Runnable() {
                @Override
                public void run() {
                    while (isReading) {
                        try {
                            if (sendStatus == -1) {
//                                // 1. 发送打开卡射频指令
                                byte[] openRfCmd = ByteUtil.hexStringToBytes("55aa0300F1000200");
//                                Log.e("lll", "发送打开卡射频指令: " + ByteUtil.bytesToHexString(openRfCmd, openRfCmd.length));
                                mSerialHelper.send(openRfCmd);
//                                mSerialHelper.send(openRfCmd);
                                mSerialHelper.resetTimeout(); // 重置超时计时器
                                sendStatus = 0;
                            }

                            // 短暂休眠避免CPU占用过高
//                            Thread.sleep(200);
                        } catch (Exception e) {
                            e.printStackTrace();
                            mHandler.obtainMessage(MSG_ERROR, "读取卡片出错: " + e.getMessage()).sendToTarget();
                            break;
                        }
                    }
                }
            }).start();
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "串口打开失败: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void stopReadCard() {
        isReading = false;
        btnStartRead.setEnabled(true);
        btnStopRead.setEnabled(false);

        if (mSerialHelper != null && mSerialHelper.isOpen()) {
            mSerialHelper.close();
        }

        tvCardStatus.setText("停止读取");
        tvCardNumber.setText("- - - - - - - -");
        sendStatus = -1;
    }

    private void parseResponse(String hexString) {
        if (TextUtils.isEmpty(hexString) || !hexString.startsWith("55AA")) {
            return;
        }

        // 解析协议头后的指令类型
        int commandPos = 8; // 55AA0300的长度
        if (hexString.length() >= commandPos + 2) {
            String command = hexString.substring(commandPos, commandPos + 2);
            Log.e("lll", "指令类型: " + command);
            mSerialHelper.resetTimeout(); // 收到响应后重置超时计时器
            switch (command) {
                case "F1": // 打开卡射频响应
                    parseOpenRfResponse(hexString);
                    break;
                case "F3": // 获取卡号响应
                    parseGetCardNumberResponse(hexString);
                    break;
                default:
                    sendStatus = -1;
                    break;
            }
        }
    }

    private void parseOpenRfResponse(String hexString)  {
        // 检查响应长度和状态
        if (hexString.length() >= 12) {
            String status = hexString.substring(10, 12);
            Log.e("lll", "状态: " + status);
            if ("01".equals(status)) {
                // 无卡
                mHandler.obtainMessage(MSG_UPDATE_CARD_STATUS, "等待卡片...").sendToTarget();
                sendStatus = -1;
                try {
                    Thread.sleep(200);
                } catch (InterruptedException e) {
                    e.printStackTrace();
                }
            } else if ("00".equals(status)) { // 有卡，长度至少为46
                mHandler.obtainMessage(MSG_UPDATE_CARD_STATUS, "检测到卡片").sendToTarget();
                // 发送获取卡号指令
                try {
                    byte[] getCardCmd = ByteUtil.hexStringToBytes("55aa0800F30002FFCA00000000");
                    mSerialHelper.send(getCardCmd);
                    mSerialHelper.resetTimeout(); // 发送新命令后重置超时计时器
                    Log.e("lll", "发送获取卡号指令: " + ByteUtil.bytesToHexString(getCardCmd, getCardCmd.length));
                } catch (Exception e) {
                    e.printStackTrace();
                    sendStatus = -1;
                    try {
                        Thread.sleep(200);
                    } catch (InterruptedException ex) {
                        e.printStackTrace();
                    }
                }
            }
        }
    }

    private void parseGetCardNumberResponse(String hexString) {
        // 解析卡号响应
        if (hexString.length() >= 26) {
            String status = hexString.substring(10, 12);

            if ("00".equals(status)) {
                // 卡号部分在第22-30位(0C 80 EE F7部分)
//                if (hexString.length() >= 30) {
//                    String cardNumber = hexString.substring(22, 30);
//                    mHandler.obtainMessage(MSG_UPDATE_CARD_NUMBER, "卡号: " + cardNumber).sendToTarget();
//                }
                String cardNumber = hexString.substring(12, 20);
                mHandler.obtainMessage(MSG_UPDATE_CARD_NUMBER, "卡号: " + cardNumber).sendToTarget();
            }
        }

        sendStatus = -1;
        try {
            Thread.sleep(200);
        } catch (InterruptedException e) {
            e.printStackTrace();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopReadCard();
    }
}