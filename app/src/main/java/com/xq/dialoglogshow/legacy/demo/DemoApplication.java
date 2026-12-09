package com.xq.dialoglogshow.legacy.demo;

import android.app.Application;
import android.app.Dialog;
import android.graphics.Color;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;

import com.xq.dialoglogshow.ShowLog;
import com.xq.dialoglogshow.core.config.ShowLogConfig;
import com.xq.dialoglogshow.core.custom.CustomPanelProvider;

/**
 * Demo Application：演示在老项目（含 Tinker HotFixApplicationLike）中的初始化与自定义扩展注册。
 */
public class DemoApplication extends Application {

    private static String sCurrentEnv = "测试环境 (TEST)";

    @Override
    public void onCreate() {
        super.onCreate();

        ShowLogConfig config = new ShowLogConfig.Builder()
                .enabled(true)
                .showFloatingView(true)
                .maxDatabaseLogLimit(5000)
                .build();
        ShowLog.init(this, config);

        // 示例：注册业务自定义扩展面板。
        ShowLog.registerCustomPanel("业务环境", new CustomPanelProvider() {
            @Override
            public void onCreateView(@NonNull ViewGroup parent, @NonNull final Dialog dialog) {
                LinearLayout container = new LinearLayout(parent.getContext());
                container.setOrientation(LinearLayout.VERTICAL);
                int pad = (int) (16 * parent.getResources().getDisplayMetrics().density);
                container.setPadding(pad, pad, pad, pad);

                final TextView tvEnv = new TextView(parent.getContext());
                tvEnv.setText("当前环境：" + sCurrentEnv);
                tvEnv.setTextColor(Color.parseColor("#F4F4F5"));
                tvEnv.setTextSize(15);
                container.addView(tvEnv);

                Button btnSwitch = new Button(parent.getContext());
                btnSwitch.setText("切换 测试 / 预发 环境");
                btnSwitch.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        sCurrentEnv = sCurrentEnv.contains("TEST") ? "预发环境 (PRE)" : "测试环境 (TEST)";
                        tvEnv.setText("当前环境：" + sCurrentEnv);
                        Toast.makeText(v.getContext(), "已切换至：" + sCurrentEnv, Toast.LENGTH_SHORT).show();
                    }
                });
                container.addView(btnSwitch);

                Button btnClose = new Button(parent.getContext());
                btnClose.setText("业务主动关闭弹框 (dialog.dismiss)");
                btnClose.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dialog.dismiss();
                    }
                });
                container.addView(btnClose);

                parent.addView(container, new ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                ));
            }

            @Override
            public void onDestroyView() {
                // 业务方可在此释放定时器、监听器或取消未完成请求。
            }
        });
    }
}
