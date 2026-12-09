package com.xq.dialoglogshow.legacy.demo;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.xq.dialoglogshow.ShowLog;
import com.xq.dialoglogshow.core.model.HttpLogPayload;

import org.json.JSONObject;

import java.util.HashMap;
import java.util.Map;

/**
 * 真机功能测试页面：覆盖纯接口 report() 上报、敏感头脱敏、悬浮球开关与自定义扩展面板。
 */
public class MainActivity extends AppCompatActivity {

    private TextView mTvStatus;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        mTvStatus = findViewById(R.id.tv_demo_status);
        updateStatus("ShowLog 状态：" + (ShowLog.isEnabled() ? "已启用（可点击右下角 LOG 悬浮球）" : "已关闭"));

        findViewById(R.id.btn_manual_success).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                reportManualLog(true);
            }
        });

        findViewById(R.id.btn_manual_fail).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                reportManualLog(false);
            }
        });

        findViewById(R.id.btn_open_network).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ShowLog.showNetworkLogs(MainActivity.this);
            }
        });

        findViewById(R.id.btn_open_custom).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ShowLog.showCustomPanel(MainActivity.this);
            }
        });

        findViewById(R.id.btn_toggle_enable).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean next = !ShowLog.isEnabled();
                ShowLog.setEnabled(next);
                updateStatus("ShowLog 状态：" + (next ? "已启用" : "已关闭"));
            }
        });
    }

    private void reportManualLog(final boolean success) {
        final JSONObject reqJson = new JSONObject();
        final JSONObject respJson = new JSONObject();
        try {
            reqJson.put("orderNo", "WMS20261209001");
            reqJson.put("operator", "demo");
            respJson.put("code", success ? 0 : 40001);
            respJson.put("msg", success ? "入库成功" : "库存不足，扣减失败");
        } catch (Throwable ignored) {
        }

        ShowLog.report(new HttpLogPayload() {
            @NonNull
            @Override
            public String getUrl() {
                return "https://wms.corp.example.com/api/v1/inbound/" + (success ? "confirm" : "deduct");
            }

            @NonNull
            @Override
            public String getMethod() {
                return "POST";
            }

            @Override
            public int getHttpCode() {
                return 200;
            }

            @NonNull
            @Override
            public String getMessage() {
                return success ? "入库成功" : "库存不足，扣减失败";
            }

            @Override
            public boolean isSuccess() {
                return success;
            }

            @Override
            public long getDurationMs() {
                return success ? 86L : 142L;
            }

            @Nullable
            @Override
            public Map<String, String> getRequestHeaders() {
                Map<String, String> map = new HashMap<>();
                map.put("Content-Type", "application/json");
                map.put("Authorization", "Bearer secret-demo-token");
                map.put("X-Client", "TTWMS-Legacy");
                return map;
            }

            @Nullable
            @Override
            public Map<String, String> getResponseHeaders() {
                Map<String, String> map = new HashMap<>();
                map.put("Content-Type", "application/json;charset=UTF-8");
                return map;
            }

            @Nullable
            @Override
            public JSONObject getRequestBody() {
                return reqJson;
            }

            @Nullable
            @Override
            public JSONObject getResponseBody() {
                return respJson;
            }

            @Nullable
            @Override
            public Throwable getThrowable() {
                return success ? null : new IllegalStateException("BizError(40001): 库存不足");
            }
        });
        updateStatus("已上报一条" + (success ? "成功" : "失败") + "日志，点击右下角 LOG 悬浮球查看");
    }

    private void updateStatus(String text) {
        mTvStatus.setText(text);
    }
}
