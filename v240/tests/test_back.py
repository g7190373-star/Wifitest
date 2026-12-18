"""Compile original/patched onBackPressed() method bodies with minimal Activity/AlertDialog doubles.
No Android runtime needed; verifies cancellation control flow only."""
from pathlib import Path
import tempfile, re, sys, subprocess
root=Path(__file__).resolve().parents[2]
src=Path(sys.argv[1]) if len(sys.argv)>1 else Path(__file__).parent/'patch'
def read_method(name):
    s=(src/(name+'.java')).read_text()
    m=re.search(r'@Override public void onBackPressed\(\)\{[^\n]*\}',s)
    return m.group() if m else ''
java='''
import java.util.function.BiConsumer;
class Base { public static void main(String[] args){BackHarness.main(args);} int back=0; public void onBackPressed(){back++;} }
class AlertDialog {
 static BiConsumer<Object,Integer> positive;
 static String message;
 static void clear(){positive=null;message=null;}
 static class Builder {
  Builder(Object o){}
  Builder setMessage(String m){message=m;return this;}
  Builder setNegativeButton(String label, BiConsumer<Object,Integer> f){return this;}
  Builder setPositiveButton(String label, BiConsumer<Object,Integer> f){positive=f;return this;}
  void show(){}
 }
}
class XcEngine {boolean autoRunning,autoPaused;int cancelled=0;void cancelAuto(){cancelled++;}}
class Main extends Base {
 Object xcPanel;boolean xcSelected,busy;
 XcEngine xcEngine;int cancelled=0,closed=0;
 void closeXcPanel(){closed++;}
 void finishFlow(String m){cancelled++;busy=false;}
__MAIN__
}
class Xc extends Base {
 boolean autoRunning,autoPaused;int cancelled;
 void cancelAuto(){cancelled++;autoRunning=autoPaused=false;}
__XC__
}
class BackHarness {
 static int pass,fail;
 static void check(String label, Runnable action){
  AlertDialog.clear();
  try {action.run();System.out.println("PASS "+label);pass++;}
  catch(Throwable t){System.out.println("FAIL "+label+" - "+t.getMessage());fail++;}
 }
 static void eq(boolean b,String m){if(!b)throw new AssertionError(m);}
 public static void main(String[] args){
 check("AX3000 idle exits normally",()->{Main m=new Main();m.onBackPressed();eq(m.back==1,"idle blocked");});
 check("AX3000 busy prompts and does not exit",()->{Main m=new Main();m.busy=true;m.onBackPressed();eq(m.back==0,"activity exits");eq(AlertDialog.positive!=null,"no dialog");eq(m.cancelled==0,"cancelled without consent");AlertDialog.positive.accept(null,0);eq(m.cancelled==1&&!m.busy,"existing cancel not called");});
 check("AX3000 completion while prompt open is not overwritten",()->{Main m=new Main();m.busy=true;m.onBackPressed();eq(AlertDialog.positive!=null,"no dialog");m.busy=false;AlertDialog.positive.accept(null,0);eq(m.cancelled==0,"completed flow cancelled");});
 check("legacy XC panel Back still closes panel",()->{Main m=new Main();m.xcPanel=new Object();m.onBackPressed();eq(m.closed==1&&m.back==0,"panel navigation changed");});
 check("XC idle exits normally",()->{Xc x=new Xc();x.onBackPressed();eq(x.back==1,"idle blocked");});
 check("XC running Back prompts, then existing cancellation",()->{Xc x=new Xc();x.autoRunning=true;x.onBackPressed();eq(x.back==0,"activity exits");eq(AlertDialog.positive!=null,"no dialog");eq(x.cancelled==0,"cancelled without consent");AlertDialog.positive.accept(null,0);eq(x.cancelled==1&&!x.autoRunning,"existing cancel not called");});
 check("XC paused Back prompts, then existing cancellation",()->{Xc x=new Xc();x.autoPaused=true;x.onBackPressed();eq(x.back==0,"activity exits");eq(AlertDialog.positive!=null,"no dialog");AlertDialog.positive.accept(null,0);eq(x.cancelled==1&&!x.autoPaused,"existing cancel not called");});
 check("XC completion during prompt not overwritten",()->{Xc x=new Xc();x.autoRunning=true;x.onBackPressed();eq(AlertDialog.positive!=null,"no dialog");x.autoRunning=false;AlertDialog.positive.accept(null,0);eq(x.cancelled==0,"completed flow cancelled");});
 System.out.printf("%d passed, %d failed%n",pass,fail);
 if(fail!=0)System.exit(1);
 }
}
'''.replace('__MAIN__',read_method('MainActivity')).replace('__XC__',read_method('XcActivity'))
with tempfile.TemporaryDirectory() as temp:
    p=Path(temp)/'BackHarness.java'
    p.write_text(java)
    sys.exit(subprocess.run(['java',str(p)]).returncode)
