package android.media;

import android.os.Binder;
import android.os.IBinder;
import android.os.IInterface;
import android.os.RemoteException;

/** Only here to compile against. The phone has the real one. */
public interface IVolumeController extends IInterface {
    void displaySafeVolumeWarning(int flags) throws RemoteException;
    void volumeChanged(int stream, int flags) throws RemoteException;
    void masterMuteChanged(int flags) throws RemoteException;
    void setLayoutDirection(int direction) throws RemoteException;
    void dismiss() throws RemoteException;
    void setA11yMode(int mode) throws RemoteException;
    void displayCsdWarning(int warning, int ms) throws RemoteException;

    abstract class Stub extends Binder implements IVolumeController {
        @Override public IBinder asBinder() { return this; }
    }
}
