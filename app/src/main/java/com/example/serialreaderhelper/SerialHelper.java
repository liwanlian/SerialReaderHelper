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
    
    // 超时控制相关
    private long lastReceiveTime = 0;
    private int timeoutMillis = 5000; // 默认超时时间5秒
    private TimeoutThread timeoutThread = null;
    private boolean isTimeoutEnabled = true;

//    public SerialHelper() {
//        this("/dev/ttyS0", 115200);
//    }

    public SerialHelper() {
        this("/dev/ttyS3", 115200);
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
        
        // 初始化超时线程
        if (isTimeoutEnabled) {
            timeoutThread = new TimeoutThread();
            timeoutThread.start();
        }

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
        
        // 停止超时线程
        if (timeoutThread != null) {
            timeoutThread.interrupt();
            timeoutThread = null;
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
            Log.e(TAG,"发送数据: " + ByteUtil.bytesToHexString(bOutArray, bOutArray.length) + "  size: " + bOutArray.length + "");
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
                        // 更新最后接收时间
                        lastReceiveTime = System.currentTimeMillis();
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
    
    // 超时控制相关方法
    public int getTimeoutMillis() {
        return timeoutMillis;
    }
    
    public void setTimeoutMillis(int timeoutMillis) {
        this.timeoutMillis = timeoutMillis;
    }
    
    public boolean isTimeoutEnabled() {
        return isTimeoutEnabled;
    }
    
    public void setTimeoutEnabled(boolean enabled) {
        this.isTimeoutEnabled = enabled;
        
        // 如果启用超时但超时线程不存在，则创建并启动
        if (enabled && isOpen && timeoutThread == null) {
            timeoutThread = new TimeoutThread();
            timeoutThread.start();
        }
        // 如果禁用超时但超时线程存在，则停止
        else if (!enabled && timeoutThread != null) {
            timeoutThread.interrupt();
            timeoutThread = null;
        }
    }
    
    // 更新最后接收时间，用于重置超时计时器
    public void resetTimeout() {
        lastReceiveTime = System.currentTimeMillis();
    }
    
    // 超时线程类
    private class TimeoutThread extends Thread {
        @Override
        public void run() {
            super.run();
            
            // 初始化最后接收时间
            lastReceiveTime = System.currentTimeMillis();
            
            while (!isInterrupted() && isOpen) {
                try {
                    Thread.sleep(100); // 检查间隔100毫秒
                    
                    long currentTime = System.currentTimeMillis();
                    if (currentTime - lastReceiveTime > timeoutMillis) {
                        // 触发超时回调
                        onTimeout();
                        // 重置最后接收时间
                        lastReceiveTime = currentTime;
                    }
                } catch (InterruptedException e) {
                    break;
                }
            }
        }
    }
    
    // 超时回调方法，子类实现
    protected abstract void onTimeout();
}