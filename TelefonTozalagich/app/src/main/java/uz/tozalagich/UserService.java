package uz.tozalagich;

import android.content.Context;

/** Shizuku orqali shell (ADB) huquqlari bilan ishlaydigan xizmat. */
public class UserService extends IUserService.Stub {
    public UserService() {}
    public UserService(Context context) {}

    @Override public void destroy() { System.exit(0); }

    @Override public String run(String script, String mode) { return Runner.exec(script, mode); }
}
