package com.example.serialreaderhelper;

import android.util.Log;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.InvalidParameterException;

import android_serialport_api.SerialPort;

public abstract class SerialHelper {
    private static final String TAG = "SerialHelper";
    private SerialPort mSerialPort = null;
    private OutputStream mOutputStream = null;
    private InputStream mInputStream = null;
    private ReadThread mReadThread = null;
    private SendThread mSendThread = null;
    private byte[] mSendQueue = null;
    private int mDelayBetweenSend = 0;
    private boolean isOpen = false;

    public SerialHelper() {
        this("/dev/ttyS0", 115200);
    }

    public SerialHelper(String sPort, int iBaudRate) {
        this.sPort = sPort;
        this.iBaudRate = iBaudRate;
    }

    private String sPort = "/dev/ttyS0"; // 默认串口号
    private int iBaudRate = 115200; // 默认波特率

    public void open() throws SecurityException, IOException, InvalidParameterException {
        if (isOpen) {
            return;
        }

        // 打开串口
        mSerialPort = new SerialPort(new File(sPort), iBaudRate, 0);
        mOutputStream = mSerialPort.getOutputStream();
        mInputStream = mSerialPort.getInputStream();

        // 初始化读取线程
        mReadThread = new ReadThread();
        mReadThread.start();

        isOpen = true;
    }

    public void close() {
        if (!isOpen) {
            return;
        }

        if (mReadThread != null) {
            mReadThread.interrupt();
            mReadThread = null;
        }

        if (mSendThread != null) {
            mSendThread.interrupt();
            mSendThread = null;
        }

        try {
            if (mOutputStream != null) {
                mOutputStream.close();
                mOutputStream = null;
            }
            if (mInputStream != null) {
                mInputStream.close();
                mInputStream = null;
            }
        } catch (IOException e) {
            e.printStackTrace();
        }

        if (mSerialPort != null) {
            mSerialPort.close();
            mSerialPort = null;
        }

        isOpen = false;
    }

    public void send(byte[] bOutArray) {
        try {
            if (mOutputStream == null) {
                Log.e(TAG, "OutputStream is null");
                return;
            }
            mOutputStream.write(bOutArray);
            mOutputStream.flush();
        } catch (IOException e) {
            Log.e(TAG, "Error sending data: " + e.getMessage());
        }
    }

    public void sendHex(String sHex) {
        byte[] bOutArray = ByteUtil.hexStringToBytes(sHex);
        send(bOutArray);
    }

    private class ReadThread extends Thread {
        @Override
        public void run() {
            super.run();
            while (!isInterrupted()) {
                int size;
                try {
                    if (mInputStream == null) {
                        break;
                    }
                    byte[] buffer = new byte[512];
                    size = mInputStream.read(buffer);
                    Log.e(TAG,"读取到数据: " + ByteUtil.bytesToHexString(buffer, size) + "  size: " + size + "");
                    if (size > 0) {
                        onDataReceived(buffer, size);
                    }
                } catch (IOException e) {
                    Log.e(TAG, "Error reading data: " + e.getMessage());
                    break;
                }
            }
        }
    }

    private class SendThread extends Thread {
        @Override
        public void run() {
            super.run();
            while (!isInterrupted()) {
                synchronized (this) {
                    while (mSendQueue == null) {
                        try {
                            wait();
                        } catch (InterruptedException e) {
                            e.printStackTrace();
                        }
                    }
                    send(mSendQueue);
                    mSendQueue = null;
                }
                try {
                    Thread.sleep(mDelayBetweenSend);
                } catch (InterruptedException e) {
                    e.printStackTrace();
                }
            }
        }
    }

    protected abstract void onDataReceived(byte[] buffer, int size);

    public boolean isOpen() {
        return isOpen;
    }

    public String getSPort() {
        return sPort;
    }

    public void setSPort(String sPort) {
        this.sPort = sPort;
    }

    public int getIBaudRate() {
        return iBaudRate;
    }

    public void setIBaudRate(int iBaudRate) {
        this.iBaudRate = iBaudRate;
    }
}