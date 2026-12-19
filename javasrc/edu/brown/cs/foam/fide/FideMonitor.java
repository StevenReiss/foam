/********************************************************************************/
/*                                                                              */
/*              FideMonitor.java                                                */
/*                                                                              */
/*      Handle interactions with message server                                 */
/*                                                                              */
/********************************************************************************/
/*      Copyright 2025 Brown University -- Steven P. Reiss                    */
/*********************************************************************************
 *  Copyright 2025, Brown University, Providence, RI.                            *
 *                                                                               *
 *                        All Rights Reserved                                    *
 *                                                                               *
 * This program and the accompanying materials are made available under the      *
 * terms of the Eclipse Public License v1.0 which accompanies this distribution, *
 * and is available at                                                           *
 *      http://www.eclipse.org/legal/epl-v10.html                                *
 *                                                                               *
 ********************************************************************************/



package edu.brown.cs.foam.fide;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.w3c.dom.Element;

import edu.brown.cs.foam.foam.FoamException;
import edu.brown.cs.foam.foam.FoamProjectManager;
import edu.brown.cs.ivy.exec.IvyExec;
import edu.brown.cs.ivy.file.IvyLog;
import edu.brown.cs.ivy.mint.MintArguments;
import edu.brown.cs.ivy.mint.MintConstants;
import edu.brown.cs.ivy.mint.MintControl;
import edu.brown.cs.ivy.mint.MintDefaultReply;
import edu.brown.cs.ivy.mint.MintHandler;
import edu.brown.cs.ivy.mint.MintMessage;
import edu.brown.cs.ivy.mint.MintReply;
import edu.brown.cs.ivy.mint.MintConstants.CommandArgs;
import edu.brown.cs.ivy.mint.MintConstants.MintSyncMode;
import edu.brown.cs.ivy.xml.IvyXml;
import edu.brown.cs.ivy.xml.IvyXmlWriter;

class FideMonitor implements FideConstants
{


/********************************************************************************/
/*                                                                              */
/*      Private Storage                                                         */
/*                                                                              */
/********************************************************************************/

private FideSystem      foam_main;
private MintControl     mint_control;
private MintControl     eclipse_control;
private boolean         bedrock_started;
private long            last_ping;

private static final String [] BOARD_ECLIPSE_START = new String [] {
      "eclipse", "eclipse.exe", "Eclipse.app",
      "STS.exe", "STS", "STS.app",
      "sts.exe", "stS", "sts.app",
      "myeclipse", "myeclipse.exe", "myeclipse.app",
      "Eclipse JEE.app", "eclipse JEE.app",
};

private static final String [] MAC_BINARY = new String [] {
   "Contents/MacOS/eclipse", "Contents/Eclipse/eclipse"
};

/********************************************************************************/
/*                                                                              */
/*      Constructors                                                            */
/*                                                                              */
/********************************************************************************/

FideMonitor(FideSystem sys,String mintid)
{ 
   foam_main = sys;
   bedrock_started = false;
   last_ping = 0;
   mint_control = MintControl.create(mintid,MintSyncMode.ONLY_REPLIES);
   eclipse_control = MintControl.create(mintid + "_bedrock",
         MintSyncMode.ONLY_REPLIES);
   
   mint_control.register("<FOAM DO='_VAR_0' />",
         new CommandHandler());
   mint_control.register("<BUBBLES DO='_VAR_0' />",
         new IdeHandler());
   eclipse_control.register("<BEDROCK TYPE='_VAR_0' />",
         new BedrockHandler());
   
   IvyLog.logD("FIDE","Listening for messages on " + mintid);
}


/********************************************************************************/
/*                                                                              */
/*      Project known                                                           */
/*                                                                              */
/********************************************************************************/

void setProject()
{
   try {
      FoamProjectManager pm = foam_main.getProjectManager();
      File mdir = pm.getMetadataDirectory();
      File edir = new File(mdir,"Eclipse");
      startBedrock(edir,eclipse_control.getMintName());
      setupEclipseProject();
      bedrock_started = true;
    }
   catch (FoamException e) {
      IvyLog.logE("FIDE","Project not set up correctly");
    }
}


private void setupEclipseProject() throws FoamException
{
   String pname = foam_main.getProperty("NAME",null);
   if (pname == null) {
      throw new FoamException("No project name");
    }
   Element rslt = sendBubblesMessage("PROJECTS",null,null);
   for (Element pxml : IvyXml.children(rslt,"PROJECT")) {
      String nm = IvyXml.getAttrString(pxml,"NAME");
      if (nm.equals(pname)) {
         IvyLog.logD("FIDE","Project already exists");
         // project already exists
         return;
       }
    }
   FoamProjectManager pm = foam_main.getProjectManager();
   File mdir = pm.getMetadataDirectory();
   File edir = new File(mdir,"Eclipse");
   File pdir = new File(edir,pname);
   pdir.mkdirs();
   
   CommandArgs props = new CommandArgs();
   props.put("ProjectName",pname);
   props.put("ProjectBase",pdir.getPath());
   props.put("ProjectDirectory",pdir.getPath());
   props.put("ProjectJunitPath","junit.jar");
   props.put("ProjectLanguage","Java");
   props.put("ProjectType","NEW");
   String pset = foam_main.getProperty("Foam.problem.set.data",null);
   props.put("ProjectCoreOptions",pset);
   IvyXmlWriter xw =  new IvyXmlWriter();
   xw.begin("PROPS");
   for (Map.Entry<String,Object> ent : props.entrySet()) {
      xw.begin("PROP");
      xw.field("NAME",ent.getKey());
      xw.field("TYPE","String");
      xw.cdataElement("VALUE",ent.getValue().toString());
      xw.end("PROP");
    }
   xw.end("PROPS");
   String cnts = xw.toString();
   xw.close();
   
   CommandArgs args = new CommandArgs("NAME",pname,
         "DIR",pdir.getPath(),
         "TYPE","NEW");
   
   Element prslt = sendBubblesMessage("CREATEPROJECT",args,cnts);
   IvyLog.logD("FIDE","Result of create project: " + 
         IvyXml.convertXmlToString(prslt));
   
   File sdir = new File(pdir,"src");
   sdir.mkdirs();
   File bdir = new File(pdir,"bin");
   bdir.mkdirs();
   Pattern pkgpat = Pattern.compile("package\s+([A-Za-z][A-Za-z0-9.]*);");
   String dpkg = null;
   for (String s : DESIGN_PREFIX) {
      Matcher m = pkgpat.matcher(s);
      if (m.find()) {
         dpkg = m.group(1);
         break;
       }
    }
   String tpkg = null;
   for (String s : TEST_PREFIX) {
      Matcher m = pkgpat.matcher(s);
      if (m.find()) {
         tpkg = m.group(1);
         break;
       }
    } 
   if (dpkg != null) {
      File ptdir = sdir;
      String [] elts = dpkg.split("\\.");
      String last = elts[elts.length-1];
      for (int i = 0; i < elts.length-1; ++i) {
         ptdir = new File(ptdir,elts[i]);
       }
      ptdir.mkdirs();
      File ttdir = sdir;
      String [] telts = tpkg.split("\\.");
      String tlast = telts[telts.length-1];
      for (int i = 0; i < telts.length-1; ++i) {
         ttdir = new File(ttdir,telts[i]);
       }
      ttdir.mkdirs();
      
      File dedir = new File(ptdir,last);
      File tedir = new File(ttdir,tlast);
      File design = pm.getDesignDirectory();
      File test = pm.getTestsDirectory();
      Path p1  = design.toPath();
      Path p2 = dedir.toPath();
      Path p3 = test.toPath();
      Path p4 = tedir.toPath();
      File spec = pm.getSpecificationDirectory();
      File spdir = new File(sdir,"specification");
      Path p5 = spec.toPath();
      Path p6 = spdir.toPath();
      
      try {
         if (!dedir.exists()) {
            p1 = p1.relativize(p2);
            Files.createSymbolicLink(p2,p1);
          }
         if (!tedir.exists()) {
            p3 = p3.relativize(p4);
            Files.createSymbolicLink(p4,p3);
          }
         if (!spdir.exists()) {
            p6 = p6.relativize(p5);
            Files.createSymbolicLink(p6,p5);
          }
       }
      catch (IOException e) {
         throw new FoamException("Problem creating eclipse source links",e);
       }
    }
}



/********************************************************************************/
/*                                                                              */
/*      Start our eclipse back end                                              */
/*                                                                              */
/********************************************************************************/

void startBedrock(File workspace,String mint) throws FoamException
{
   IvyLog.logI("FIDE","Starting bedrock/eclipse " + workspace + " " + mint);
   
   String arch = System.getProperty("os.arch");
   String prop = "edu.brown.cs.bubbles.baseide." + arch;
   String eclipsedir = foam_main.getProperty(prop,null);
   File ef = new File(eclipsedir);
   File ef1 = null;
   for (String s : BOARD_ECLIPSE_START) {
      ef1 = new File(ef,s);
      if (ef1.exists() && ef1.canExecute()) break;
    }
   if (ef1 != null && ef1.isDirectory()) {
      for (String s: MAC_BINARY) {
         File ef2 = new File(ef1,s);
         if (ef2.exists() && ef2.canExecute()) {
            ef1 = ef2;
            break;
          }
       }
    }
   if (ef1 == null || !ef1.exists() || !ef1.canExecute()) {
      ef1 = new File(ef,"eclipse");
    }
   String efp = ef1.getPath();
   if (efp.endsWith(".app") || efp.endsWith(".exe")) {
      efp = efp.substring(0,efp.length()-4);
    }
   if (!ef1.exists()) {
      System.err.println("Can't find bubbles version of eclipse to run");
      throw new FoamException("No eclipse");
    }
   
   File ec2 = workspace;
   
   String cmd = ef1.getAbsolutePath();
   cmd += " -application edu.brown.cs.bubbles.bedrock.application";
   cmd += " -data " + ec2.getAbsolutePath();
   cmd += " -nosplash";
   cmd += " -vmargs -Dedu.brown.cs.bubbles.MINT=" + mint;
   cmd += " -Xmx16000m";
   
   
   try {
      for (int i = 0; i < 250; ++i) {
         try {
            Thread.sleep(1000);
          }
         catch (InterruptedException e) { }
         if (pingEclipse()) {
            CommandArgs a1 = new CommandArgs("LEVEL","DEBUG");
            sendBubblesMessage("LOGLEVEL",a1,null);
            sendBubblesMessage("ENTER",null,null);
            return;
          }
         if (i == 0) {
            IvyLog.logI("FIDE","RUN: " + cmd);
            new IvyExec(cmd);
//          pongEclipse();
          }
       }
    }
   catch (IOException e) {
      IvyLog.logE("FIDE","Problem with eclipse",e);
    }
   
   throw new FoamException("Problem running Eclipse: " + cmd);
}



Element sendBubblesMessage(String cmd,CommandArgs args,String cnts)
{
   MintDefaultReply rply = new MintDefaultReply();
   IvyXmlWriter xw = new IvyXmlWriter();
   xw.begin("BUBBLES");
   xw.field("DO",cmd);
   if (args != null) {
      for (Map.Entry<String,Object> ent : args.entrySet()) {
         xw.field(ent.getKey(),ent.getValue());
       }
    }
   xw.field("MSGSOURCE","FOAM");
   if (cnts != null) {
      xw.xmlText(cnts);
    }
   xw.end("BUBBLES");
   
   String msg = xw.toString();
   xw.close();
   
   IvyLog.logD("FIDE","Send to bedrock: " + msg);
   
   eclipse_control.send(msg,rply,MintControl.MINT_MSG_FIRST_NON_NULL);
   
   Element rslt = rply.waitForXml(60000);
   
   IvyLog.logD("FIDE","Reply from bedrock: " + IvyXml.convertXmlToString(rslt));
   
   return rslt;
}

boolean pingEclipse()
{
   MintDefaultReply rply = new MintDefaultReply();
   String msg = "<BUBBLES DO='PING' />";
   IvyLog.logD("FIDE","Send to bubbles: " + msg);
   sendEclipse(msg,rply,MintControl.MINT_MSG_FIRST_NON_NULL); 
   
   String r = rply.waitForString(500);
   
   return r != null;
}




/********************************************************************************/
/*                                                                              */
/*      Command methods                                                         */
/*                                                                              */
/********************************************************************************/

public void register(String pat,MintHandler hdlr) 
{
   mint_control.register(pat,hdlr);
}


boolean sendPing()
{
   try (IvyXmlWriter xw = new IvyXmlWriter()) {
      xw.begin("FOAMREPLY");
      xw.field("DO","PING");
      xw.end("FOAMREPLY");
      MintDefaultReply mdr = new MintDefaultReply();
      mint_control.send(xw.toString(),mdr,
            MintConstants.MINT_MSG_FIRST_NON_NULL);
      String s = mdr.waitForString();
      if (s != null) return true;
    }
   return false;
}


Element sendFoamMessage(String cmd,CommandArgs args,String cnts)
{
   MintDefaultReply rply = new MintDefaultReply();
   
   IvyXmlWriter xw = new IvyXmlWriter();
   xw.begin("FOAMEXEC");
   xw.field("DO",cmd);
   if (args != null) {
      for (Map.Entry<String,Object> ent : args.entrySet()) {
         xw.field(ent.getKey(),ent.getValue());
       }
    }
   if (cnts != null) {
      xw.xmlText(cnts);
    }
   xw.end("FOAMEXEC");
   
   String msg = xw.toString();
   xw.close();
   
   IvyLog.logD("FIDE","Send to form front end: " + msg);
   
   mint_control.send(msg,rply,MintControl.MINT_MSG_FIRST_NON_NULL);
   
   Element rslt = rply.waitForXml(60000);
   
   IvyLog.logD("FIDE","Reply from froth: " + IvyXml.convertXmlToString(rslt));
   
   return rslt;
}

void send(String msg) 
{
   mint_control.send(msg);
}

void send(String msg,MintReply rply,int fgs)
{
   mint_control.send(msg,rply,fgs);
}


void sendEclipse(String msg,MintReply rply,int fgs)
{
   eclipse_control.send(msg,rply,fgs);
}


/********************************************************************************/
/*                                                                              */
/*      Handler classes                                                         */
/*                                                                              */
/********************************************************************************/

private final class CommandHandler implements MintHandler {
   
   @Override public void receive(MintMessage msg,MintArguments args) {
      IvyLog.logD("FIDE","PROCESS MSG COMMAND " + msg.getText());
      String cmd = args.getArgument(0);
      Element xml = msg.getXml();
      try {
         if (bedrock_started) {
            String rslt = foam_main.processXMLCommand(cmd,xml);
            IvyLog.logD("FIDE","Reply for " + cmd + ": " + rslt);
            msg.replyTo(rslt);
          }
         else {
            msg.replyTo();
          }
       }
      catch (Throwable t) {
         IvyLog.logE("FIDE","Problem processing FOAM command",t);
       }
    }
   
}       // end of inner class CommandHandler


private final class IdeHandler implements MintHandler {

   @Override public void receive(MintMessage msg,MintArguments args) {
      IvyLog.logD("FIDE","PROCESS IDE COMMAND " + msg.getText());
      String cmd = args.getArgument(0);
      try {      
         String smsg = msg.getText();
         switch (cmd) {
            case "EXIT" :
               eclipse_control.send(smsg,new IdeExitHandler(msg),
                     MintControl.MINT_MSG_FIRST_NON_NULL);       
               IvyLog.logD("FOAM","EXIT from Code Bubbles");
               break;
               
               // might want to capture other commands rather than send them to Eclipse
               
            default :
               if (bedrock_started) {
                  MintReply rply = new IdeReplyHandler(msg);
                  IvyLog.logD("FIDE","Sending to bedrock: " + smsg);
                  eclipse_control.send(smsg,rply,
                        MintControl.MINT_MSG_FIRST_NON_NULL);
                }
               else {
                  msg.replyTo();
                }
               break;
          }
       }
      catch (Throwable t) {
         IvyLog.logE("FIDE","Problem processing IDE command",t);
       }
    }
   
}       // end of inner class IdeHandler


private final class IdeReplyHandler implements MintReply {
   
   private MintMessage for_message;
   
   IdeReplyHandler(MintMessage msg) {
      for_message = msg;
    }
   
   @Override public void handleReply(MintMessage msg,MintMessage reply) {
      IvyLog.logD("FIDE","Reply for " + msg.getText() + " " +
            for_message.getText());
      last_ping = System.currentTimeMillis(); 
      try {
         if (reply == null) {
            IvyLog.logD("FIDE","Received IDE without reply");
            for_message.replyTo();
          }
         else {
            String rslt = reply.getText();
            IvyLog.logD("FIDE","Received IDE reply\n" +
                  reply + " " + rslt);
            for_message.replyTo(rslt);
          }
         IvyLog.logD("FIDE","Reply done");
       }
      catch (Throwable t) {
         IvyLog.logE("FIDE","Problem with IDE reply handling",t);
       }
    }
   
   @Override public void handleReplyDone(MintMessage msg) {
      IvyLog.logD("FIDE","IDE reply done");
//    for_message.replyTo();
    }
   
}       // end of inner class IdeReplyHandler



private final class IdeExitHandler implements MintReply {
   
   private MintMessage for_message;
   
   IdeExitHandler(MintMessage msg) {
      for_message = msg;
    }
   
   @Override public void handleReply(MintMessage msg,MintMessage reply) {
      if (reply == null) {
         for_message.replyTo();
       }
      else {
         for_message.replyTo(reply.getText());
       }
    }
   
   @Override public void handleReplyDone(MintMessage msg) {
      System.exit(0);
    }

}       // end of inner class IdeReplyHandler



private final class BedrockHandler implements MintHandler {

   @Override public void receive(MintMessage msg,MintArguments args) {
      IvyLog.logD("FIDE","Received from bedrock: " + msg.getText());
      last_ping = System.currentTimeMillis();
      String cmd = args.getArgument(0);
      if (cmd.startsWith("PING")) {
         if (bedrock_started) {
            msg.replyTo("<PONG/>");
            IvyLog.logD("FIDE","Replying to ping");
//          pingEclipse();
            if (last_ping == 0) {
               ExitHandler eh = new ExitHandler();
               eh.start();
             }
            last_ping = System.currentTimeMillis();
            IvyLog.logD("FIDE","Last ping at " + last_ping);
          }
       }
      else {
         IvyLog.logD("FIDE","Pending message " + msg);
         mint_control.send(msg.getText(),new IdeReplyHandler(msg),
               MintControl.MINT_MSG_FIRST_NON_NULL);
       }
    }
   
}       // end of inner class BedrockHandler



private class ExitHandler extends Thread {
   
   ExitHandler() {
      super("FoamExitChecker");
    }
   
   @Override public void run() {
      for ( ; ; ) {
         long now = System.currentTimeMillis();
         if (last_ping > 0 && now-last_ping > 300000) {
            IvyLog.logD("FIDE","Exiting without ping from front end " +
                  now + " " + last_ping);
            System.exit(0);
          }
         try {
            Thread.sleep(10000);
          }
         catch (InterruptedException e) { }
       }
    }
   
}



}       // end of class FideMonitor




/* end of FideMonitor.java */

