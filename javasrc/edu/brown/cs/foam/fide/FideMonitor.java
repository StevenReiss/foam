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

import org.w3c.dom.Element;

import edu.brown.cs.ivy.file.IvyLog;
import edu.brown.cs.ivy.mint.MintArguments;
import edu.brown.cs.ivy.mint.MintConstants;
import edu.brown.cs.ivy.mint.MintControl;
import edu.brown.cs.ivy.mint.MintDefaultReply;
import edu.brown.cs.ivy.mint.MintHandler;
import edu.brown.cs.ivy.mint.MintMessage;
import edu.brown.cs.ivy.mint.MintReply;
import edu.brown.cs.ivy.mint.MintConstants.MintSyncMode;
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
private MintControl     eclispe_control;



/********************************************************************************/
/*                                                                              */
/*      Constructors                                                            */
/*                                                                              */
/********************************************************************************/

FideMonitor(FideSystem sys,String mintid)
{ 
   foam_main = sys;
   mint_control = MintControl.create(mintid,MintSyncMode.ONLY_REPLIES);
   eclispe_control = MintControl.create(mintid + "_bedrock",
         MintSyncMode.ONLY_REPLIES);
   
   mint_control.register("<FOAM DO='_VAR_0' />",
         new CommandHandler());
   mint_control.register("<BUBBLES DO='_VAR_0' />",
         new IdeHandler());
   eclispe_control.register("<BEDROCK SOURCE='ECLISPE' TYPE='_VAR_0' />",
         new BedrockHandler());
   
   IvyLog.logD("FIDE","Listening for messages on " + mintid);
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


void send(String msg) 
{
   mint_control.send(msg);
}

void send(String msg,MintReply rply,int fgs)
{
   mint_control.send(msg,rply,fgs);
}


void pongEclipse()
{
   mint_control.register("<BEDROCK TYPE='PING' />",
         new BubblesPingHandler());
}


/********************************************************************************/
/*                                                                              */
/*      Handler classes                                                         */
/*                                                                              */
/********************************************************************************/

private final class CommandHandler implements MintHandler {
   
   @Override public void receive(MintMessage msg,MintArguments args) {
      IvyLog.logD("LIMBA","PROCESS MSG COMMAND " + msg.getText());
      String cmd = args.getArgument(0);
      Element xml = msg.getXml();
      String rslt = foam_main.processXMLCommand(cmd,xml);
      IvyLog.logD("FOAM","Reply for " + cmd + ": " + rslt);
      msg.replyTo(rslt);
    }
   
}       // end of inner class CommandHandler


private final class BubblesPingHandler implements MintHandler {
   
   @Override public void receive(MintMessage msg,MintArguments args) {
      msg.replyTo("<PONG/>");
    }
   
}       // end of inner class PingHandler


private final class IdeHandler implements MintHandler {

   @Override public void receive(MintMessage msg,MintArguments args) {
      IvyLog.logD("LIMBA","PROCESS IDE COMMAND " + msg.getText());
      String cmd = args.getArgument(0);
      switch (cmd) {
         case "EXIT" :
            eclispe_control.send(msg.getText(),new IdeExitHandler(msg),
                  MintControl.MINT_MSG_FIRST_NON_NULL);       
            IvyLog.logD("FOAM","EXIT from Code Bubbles");
            break;
            
         // might want to capture other commands rather than send them to Eclipse
            
         default :
            // should do this in a safer way
            String smsg = msg.getText();
            MintReply rply = new IdeReplyHandler(msg);
            eclispe_control.send(smsg,rply,MintControl.MINT_MSG_FIRST_NON_NULL);
       }
    }
   
}       // end of inner class IdeHandler


private final class IdeReplyHandler implements MintReply {
   
   private MintMessage for_message;
   
   IdeReplyHandler(MintMessage msg) {
      for_message = msg;
    }
   
   @Override public void handleReply(MintMessage msg,MintMessage reply) {
      for_message.replyTo(reply.getText());
    }
   
   @Override public void handleReplyDone(MintMessage msg) {
      for_message.replyTo();
    }
   
}       // end of inner class IdeReplyHandler



private final class IdeExitHandler implements MintReply {
   
   private MintMessage for_message;
   
   IdeExitHandler(MintMessage msg) {
      for_message = msg;
    }
   
   @Override public void handleReply(MintMessage msg,MintMessage reply) {
      for_message.replyTo(reply.getText());
    }
   
   @Override public void handleReplyDone(MintMessage msg) {
      for_message.replyTo();
      System.exit(0);
    }

}       // end of inner class IdeReplyHandler



private final class BedrockHandler implements MintHandler {

   @Override public void receive(MintMessage msg,MintArguments args) {
      mint_control.send(msg.getText(),new IdeReplyHandler(msg),
            MintControl.MINT_MSG_FIRST_NON_NULL);
    }
   
}       // end of inner class BedrockHandler






}       // end of class FideMonitor




/* end of FideMonitor.java */

