/********************************************************************************/
/*                                                                              */
/*              FideCommandFactory.java                                         */
/*                                                                              */
/*      description of class                                                    */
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
import java.io.InputStream;
import java.util.List;

import org.json.JSONObject;
import org.w3c.dom.Element;

import edu.brown.cs.foam.foam.FoamDifferenceEngine;
import edu.brown.cs.foam.foam.FoamElementManager;
import edu.brown.cs.foam.foam.FoamElement;
import edu.brown.cs.foam.foam.FoamException;
import edu.brown.cs.foam.foam.FoamLLMManager;
import edu.brown.cs.foam.foam.FoamSpecManager;
import edu.brown.cs.foam.foam.FoamVersionManager;
import edu.brown.cs.ivy.exec.IvyExec;
import edu.brown.cs.ivy.file.IvyFile;
import edu.brown.cs.ivy.file.IvyLog;
import edu.brown.cs.ivy.xml.IvyXml;
import edu.brown.cs.ivy.xml.IvyXmlWriter;

class FideCommandFactory implements FideConstants
{

/********************************************************************************/
/*                                                                              */
/*      Private Storage                                                         */
/*                                                                              */
/********************************************************************************/

private FideSystem      foam_main;



/********************************************************************************/
/*                                                                              */
/*      Constructors                                                            */
/*                                                                              */
/********************************************************************************/

FideCommandFactory(FideSystem sys)
{ 
   foam_main = sys;
}



/********************************************************************************/
/*                                                                              */
/*      Command creation methods                                                */
/*                                                                              */
/********************************************************************************/

FoamCommand createCommand(Element xml)
{
   String cmd = IvyXml.getAttrString(xml,"DO");
   if (cmd == null) {
      IvyLog.logI("FIDE","Null command given");
      return null;
    }
   cmd = cmd.toUpperCase();
   FoamCommandType fct = null;
   try {
      fct = FoamCommandType.valueOf(cmd);
    }
   catch (Throwable t) {
      IvyLog.logE("FIDE","Illegal command " + cmd);
      return null;
    }
   
   FoamCommand rslt = null;
   switch (fct) {
      default :
         IvyLog.logE("FIDE","Illegal command " + cmd);
         return null;
      case AGENT :
         rslt = new CommandAgent(xml);
         break;
      case CLEAR :
         rslt = new CommandClear(xml);
         break;
      case COMMIT :
         rslt = new CommandCommit(xml);
         break;
      case CREATE :
         rslt = new CommandCreate(xml);
         break;
      case DIFFS :
         rslt = new CommandDiffs(xml);
         break;
      case EDIT :
         rslt = new CommandEdit(xml);
         break;
      case EDITED :
         rslt = new CommandEdited(xml);
         break;
      case EXIT :
         rslt = new CommandExit(xml);
         break;
      case FIND :
         rslt = new CommandFind(xml);
         break;
      case HIERARCHY :
         rslt = new CommandHierarchy(xml);
         break;
      case QUERY :
         rslt = new CommandQuery(xml);
         break;
      case PING :
         rslt = new CommandPing(xml);
         break;
      case PROJECT :
         rslt = new CommandProject(xml);
         break;
      case SETMODEL :
         rslt = new CommandSetModel(xml);
         break;
      case STYLE :
         rslt = new CommandStyle(xml);
         break;
      case SETVERSION :
         rslt = new CommandSetVersion(xml);
         break;
      case SHELL :
         rslt = new CommandShell(xml);
         break;
      case STATUS :
         rslt = new CommandStatus(xml);
         break;
      case UPDATE :
         rslt = new CommandUpdate(xml);
         break;
      case VERSIONS :
         rslt = new CommandVersions(xml);
         break;
      case SPECDATA :
         rslt = new CommandSpecData(xml);
         break;

    }
   
   return rslt;
}


/********************************************************************************/
/*                                                                              */
/*      Base for commands                                                       */
/*                                                                              */
/********************************************************************************/

private abstract class CommandBase implements FoamCommand {
   
   private String command_name;
   
   CommandBase(Element xml) {
      command_name = IvyXml.getAttrString(xml,"DO");
    }
   
   @Override public void process(IvyXmlWriter rslt) {
      boolean retry = true;
      for (int i = 0; retry && i < 10; ++i) {
         retry = false;
         try {
            localProcess(rslt);
          }
         catch (FoamException e) {
            IvyLog.logE("FIDE","Problem processinq " + getCommandName(),e);
          }
         catch (IOException e) {
            IvyLog.logE("FIDE","I/O Problem processinq " +
                  getCommandName(),e);
          }
         catch (InterruptedException e) {
            IvyLog.logE("FIDE","Command " + getCommandName() + 
                  " interrputed",e);
            retry = true;
          }
         catch (Throwable t) {
            IvyLog.logE("FIDE","Problem with " + getCommandName(),t);
          }
         if (retry) {
            rslt.clear();
          }
       }
    }
   
   @Override public String getCommandName()             { return command_name; }
   
   @Override public boolean isImmediate()               { return true; }
   
   protected abstract void localProcess(IvyXmlWriter rslt) throws Exception;
   
}       // end of inner class CommandBase



/********************************************************************************/
/*                                                                              */
/*      Ping command                                                            */
/*                                                                              */
/********************************************************************************/

private class CommandPing extends CommandBase {  
   
   CommandPing(Element xml) { 
      super(xml);
    }
   
   @Override public void localProcess(IvyXmlWriter xw) throws Exception {
      xw.text("PONG");
    }
   
}       // end of inner class CommandPing



/********************************************************************************/
/*                                                                              */
/*      Exit command                                                            */
/*                                                                              */
/********************************************************************************/

private class CommandExit extends CommandBase {  
   
   private boolean keep_limba;
   
   CommandExit(Element xml) { 
      super(xml);
      keep_limba = IvyXml.getAttrBool(xml,"KEEP");
    }
   
   @Override public void localProcess(IvyXmlWriter xw) throws Exception {
      if (!keep_limba) {
         FoamLLMManager llm = foam_main.getLLMManager();
         llm.terminate();
       }
      System.exit(0);
    }
   
}       // end of inner class CommandPing



/********************************************************************************/
/*                                                                              */
/*      SHELL command                                                           */
/*                                                                              */
/********************************************************************************/

private class CommandShell extends CommandBase {
   
   private String shell_command;
   
   CommandShell(Element xml) {
      super(xml);
      shell_command = IvyXml.getTextElement(xml,"COMMAND");
    }
   
   @Override public void localProcess(IvyXmlWriter xw) throws FoamException {
      try {
         IvyExec ex = new IvyExec(shell_command,
               IvyExec.READ_OUTPUT|IvyExec.ERROR_OUTPUT);
         String cnts = IvyFile.loadFile(ex.getInputStream());
         xw.cdataElement("OUTPUT",cnts);
       }
      catch (Throwable t) {
         throw new FoamException("Problem running command",t);
       }
    }
   
}       // end of inner class CommandShell



/********************************************************************************/
/*                                                                              */
/*      Project command                                                         */
/*                                                                              */
/********************************************************************************/

private class CommandProject extends CommandBase {
   
   private String project_dir;
   
   CommandProject(Element xml) {
      super(xml);
      project_dir = IvyXml.getAttrString(xml,"PROJECT");
    }
   
   @Override public void localProcess(IvyXmlWriter xw) throws Exception {
      foam_main.getProjectManager().setProject(project_dir);
    }

}       // end of inner class CommandProject



/********************************************************************************/
/*                                                                              */
/*      CREATE command                                                         */
/*                                                                              */
/********************************************************************************/

private class CommandCreate extends CommandBase {

   private String project_dir;
   private String project_name;
   private boolean remove_old;
   
   CommandCreate(Element xml) {
      super(xml);
      project_dir = IvyXml.getAttrString(xml,"PROJECT");
      project_name = IvyXml.getAttrString(xml,"NAME");
      remove_old = IvyXml.getAttrBool(xml,"REMOVE"); 
    }
   
   @Override public void localProcess(IvyXmlWriter xw) throws FoamException {
      File dirf = new File(project_dir);
      if (dirf.exists() && remove_old) {
         try {
            IvyFile.remove(dirf);
          }
         catch (IOException e) {
            throw new FoamException("Can't remove previous project",e);
          }
       }
      foam_main.getProjectManager().createProject(project_name,project_dir);
    }

}       // end of inner class CommandCreate




/********************************************************************************/
/*                                                                              */
/*      EDITED command                                                          */
/*                                                                              */
/********************************************************************************/

private class CommandEdited extends CommandBase {
   
   private String file_name;
   private String file_contents;
   
   CommandEdited(Element xml) {
      super(xml);
      file_name = IvyXml.getAttrString(xml,"FILE");
      file_contents = IvyXml.getTextElement(xml,"CONTENT");
    }
   
   @Override public void localProcess(IvyXmlWriter xw) throws FoamException {
      String cnts = file_contents;
      File fnm = foam_main.getElementManager().getDocumentPath(file_name);
      if (file_contents == null || file_contents.isBlank()) {
         try {
            cnts = IvyFile.loadFile(fnm);
          }
         catch (IOException e) {
            throw new FoamException("Can't access contents of " + fnm);
          }
       }
      foam_main.getElementManager().updateDocument(file_name,cnts);
    }

}       // end of inner class CommandEdited



/********************************************************************************/
/*                                                                              */
/*      EDIT command -- request to edit a document                              */
/*                                                                              */
/********************************************************************************/

private class CommandEdit extends CommandBase {

   private String element_name;
   private String edit_text;
   
   CommandEdit(Element xml) {
      super(xml);
      element_name = IvyXml.getAttrString(xml,"NAME");
      edit_text = IvyXml.getTextElement(xml,"EDIT");
    }
   
   @Override public void localProcess(IvyXmlWriter xw) throws FoamException {
      FoamSpecManager sm = foam_main.getSpecManager();
      String rslt = sm.editSpecification(element_name,edit_text);
      xw.cdataElement("CONTENTS",rslt);
    }

}       // end of commandEdit



/********************************************************************************/
/*                                                                              */
/*      HIERARCHY command                                                       */
/*                                                                              */
/********************************************************************************/

private class CommandHierarchy extends CommandBase {
   
   private String file_name;
   
   CommandHierarchy(Element xml) {
      super(xml);
      file_name = IvyXml.getAttrString(xml,"NAME");
    }
   
   @Override public void localProcess(IvyXmlWriter xw) throws FoamException {
      FoamElementManager docmgr = foam_main.getElementManager();
      List<FoamElement> elts = null;
      if (file_name != null) {
         FoamElement root = docmgr.getRootElement(file_name);
         elts = List.of(root);
       }
      else {
         elts = docmgr.findRootElements(); 
       }
      for (FoamElement fe : elts) {
         fe.outputXml(xw);
       }
    }
   
}       // end of inner class CommandHierarchy



/********************************************************************************/
/*                                                                              */
/*      Command SETVERSION                                                      */
/*                                                                              */
/********************************************************************************/

private class CommandSetVersion extends CommandBase {

   private String version_name;
   
   CommandSetVersion(Element xml) {
      super(xml);
      version_name = IvyXml.getAttrString(xml,"VERSION");
    }
   
   @Override public void localProcess(IvyXmlWriter xw) throws FoamException {
      if (version_name == null || version_name.isBlank()) {
         throw new FoamException("No version name specified");
       }
      FoamVersionManager vm = foam_main.getVersionManager();
      
      switch (version_name) {
         case "UNDO" :
         case "PREVIOUS" :
         case "-" :
            vm.undo();
            break;
         case "REDO" :
         case "NEXT" :
         case "+" :
            vm.redo();
            break;
         default :
            vm.setVersion(version_name);
            break;
       }
    }
   
}       // end of inner class CommandSetVersion



/********************************************************************************/
/*                                                                              */
/*      Command COMMIT                                                          */
/*                                                                              */
/********************************************************************************/

private class CommandCommit extends CommandBase {

   private String tag_name;
   
   CommandCommit(Element xml) {
      super(xml);
      tag_name = IvyXml.getAttrString(xml,"VERSION");
    }
   
   @Override public void localProcess(IvyXmlWriter xw) throws FoamException {
      FoamVersionManager vm = foam_main.getVersionManager();
      vm.commit(tag_name);
    }
   
}       // end of inner class CommandCommit



/********************************************************************************/
/*                                                                              */
/*      Command VERSIONS to list version info                                   */
/*                                                                              */
/********************************************************************************/

private class CommandVersions extends CommandBase {

   CommandVersions(Element xml) {
      super(xml);
    }
   
   @Override public void localProcess(IvyXmlWriter xw) throws FoamException {
      FoamVersionManager vm = foam_main.getVersionManager();
      List<String> vers = vm.getAvailableVersions();
      for (String s :vers) {
         xw.xmlText(s);
       }
    }
   
}       // end of inner class CommandVersions


/********************************************************************************/
/*                                                                              */
/*      CLEAR history command                                                   */
/*                                                                              */
/********************************************************************************/

private class CommandClear extends CommandBase {
   
   CommandClear(Element xml) {
      super(xml);
    }
   
   @Override public void localProcess(IvyXmlWriter xw) throws FoamException {
      FoamLLMManager lm = foam_main.getLLMManager();
      lm.clearHistory();
    }

}       // end of inner class CommandClear



/********************************************************************************/
/*                                                                              */
/*      SETMODEL command to set LLM model                                       */
/*                                                                              */
/********************************************************************************/

private class CommandSetModel extends CommandBase {
   
   private String model_name; 
   
   CommandSetModel(Element xml) {
      super(xml);
      model_name = IvyXml.getAttrString(xml,"MODEL");
    }
   
   @Override public void localProcess(IvyXmlWriter xw) throws FoamException {
      FoamLLMManager lm = foam_main.getLLMManager();
      lm.setModel(model_name);
    }

}       // end of inner class CommandSetModel



/********************************************************************************/
/*                                                                              */
/*      STYLE command to set Java style                                         */
/*                                                                              */
/********************************************************************************/

private class CommandStyle extends CommandBase {
   
   private String style_text; 
   
   CommandStyle(Element xml) {
      super(xml);
      style_text = IvyXml.getTextElement(xml,"STYLE");
    }
   
   @Override public void localProcess(IvyXmlWriter xw) throws FoamException {
      FoamLLMManager lm = foam_main.getLLMManager();
      lm.setStyle(style_text);
    }

}       // end of inner class CommandSetModel


/********************************************************************************/
/*                                                                              */
/*      UPDATE command to update one spec from another                          */
/*                                                                              */
/********************************************************************************/

private class CommandUpdate extends CommandBase {

   private FoamDocumentType source_type;
   private FoamDocumentType target_type;
   private boolean preserve_old;
   
   CommandUpdate(Element xml) {
      super(xml);
      source_type = IvyXml.getAttrEnum(xml,"SOURCE",FoamDocumentType.UNKNOWN);
      target_type = IvyXml.getAttrEnum(xml,"TARGET",FoamDocumentType.UNKNOWN);
      preserve_old = IvyXml.getAttrBool(xml,"PRESERVE");
    }
   
   @Override public void localProcess(IvyXmlWriter xw) throws FoamException {
      FoamSpecManager sm = foam_main.getSpecManager();
      sm.mapSpecification(source_type,target_type,preserve_old);
    }
   
}       // end of inner class CommandUpdate



/********************************************************************************/
/*                                                                              */
/*      FIND command to identify links                                          */
/*                                                                              */
/********************************************************************************/

private class CommandFind extends CommandBase {

   private String from_element;
   private int    from_line;
   
   CommandFind(Element xml) {
      super(xml);
      from_element = IvyXml.getAttrString(xml,"NAME");
      from_line = IvyXml.getAttrInt(xml,"LINE");
    }
   
   @Override public void localProcess(IvyXmlWriter xw) throws FoamException {
      IvyLog.logD("FIDE","Handle find links " + from_element + " " + from_line);

    }
   
}       // end of inner class CommandFind



/********************************************************************************/
/*                                                                              */
/*      STATUS command to provide document status info                          */
/*                                                                              */
/********************************************************************************/

private class CommandStatus extends CommandBase {
   
   private String for_file;
   
   CommandStatus(Element xml) {
      super(xml);
      for_file = IvyXml.getAttrString(xml,"FILE");
    }
   
   @Override public void localProcess(IvyXmlWriter xw) throws FoamException {
      FoamSpecManager sm = foam_main.getSpecManager();
      sm.getStatus(for_file,xw);
    }
   
}       // end of inner class CommandStatus


/********************************************************************************/
/*                                                                              */
/*      DIFFS command to find diffs between two versions of a spec              */
/*                                                                              */
/********************************************************************************/

private class CommandDiffs extends CommandBase {

   private String doc_file;
   private FoamDocumentType doc_type;
   private String from_version;
   private String to_version;
   
   CommandDiffs(Element xml) {
      super(xml);
      doc_file = IvyXml.getAttrString(xml,"FILE");
      doc_type = IvyXml.getAttrEnum(xml,"TYPE",FoamDocumentType.UNKNOWN);
      from_version = IvyXml.getAttrString(xml,"FROM");
      to_version = IvyXml.getAttrString(xml,"TO");
    }
   
   @Override public void localProcess(IvyXmlWriter xw) throws FoamException {
      if (doc_file != null) {
         FoamElementManager dm = foam_main.getElementManager();
         doc_type = dm.getDocumentType(doc_file);
       }
      FoamDifferenceEngine differ = foam_main.getDiffManager();
      String rslt = differ.computeDifferences(doc_type,
            from_version,to_version);
      xw.cdataElement("DIFFERENCES",rslt);
    }
   
}       // end of inner class CommandDiffs



/********************************************************************************/
/*                                                                              */
/*      Handle QUERY command                                                    */
/*                                                                              */
/********************************************************************************/

private class CommandQuery extends CommandBase {

   private String  for_document;
   private String  query_text;
   
   CommandQuery(Element xml) {
      super(xml);
      for_document = IvyXml.getAttrString(xml,"NAME");
      query_text = IvyXml.getTextElement(xml,"QUERY");
    }
   
   @Override public void localProcess(IvyXmlWriter xw) throws FoamException {
      IvyLog.logD("FIDE","Handle QUERY " + for_document + " " + query_text);
    }
   
}       // end of inner class CommandQuery



/********************************************************************************/
/*                                                                              */
/*      Handle AGENT command for LLM agents                                     */
/*                                                                              */
/********************************************************************************/

private class CommandAgent extends CommandBase {

   private String agent_name;
   private String agent_element;
   
   CommandAgent(Element xml) {
      super(xml);
      agent_name = IvyXml.getAttrString(xml,"NAME");
      agent_element = IvyXml.getAttrString(xml,"ELEMENT");
    }
   
   @Override public void localProcess(IvyXmlWriter xw) throws FoamException {
      if (agent_name == null || agent_name.isBlank()) {
         throw new FoamException("No agent specified");
       }
      JSONObject rslt = null;
      FoamElementManager fm = foam_main.getElementManager();
      FoamElement fe;
      switch (agent_name) {
         case "ELEMENT" :
            if (agent_element == null) {
               throw new FoamException("No element specified");
             }
            fe = fm.getElement(agent_element);
            rslt = fe.outputJson();
            break;
         case "LINKS" :
            if (agent_element == null) {
               throw new FoamException("No element specified");
             }
            // find links to/from element and output to json
            // this should use link manager
            break;
         case "LIST" :
            if (agent_element == null) {
               throw new FoamException("No item specified");
             }
            fe = fm.getElement(agent_element);
            fe.outputList();
            break;
       }
      
      if (rslt != null) {
         xw.cdataElement("JSON",rslt.toString(2));
       }
    }
   
}       // end of inner class CommandAgent



/********************************************************************************/
/*                                                                              */
/*      SPECDATA command -- return specification file relationship data         */
/*                                                                              */
/********************************************************************************/


private class CommandSpecData extends CommandBase {

   CommandSpecData(Element xml) {
      super(xml);
    }
   
   @Override public void localProcess(IvyXmlWriter xw) throws FoamException {
      String specfile = "docspec.xml";
      try {
         InputStream ins = getClass().getClassLoader().getResourceAsStream(specfile);
         if (ins == null) {
            ins = getClass().getClassLoader().getResourceAsStream("resources/" + specfile);
          }
         if (ins != null) {
            String sd = IvyFile.loadFile(ins);
            xw.xmlText(sd);
          }
       }
      catch (IOException e) { 
         IvyLog.logE("FIDE","Problem loading docspec.xml",e);
       }
    }

}       // end of inner class CommandSpecData




}       // end of class FideCommandFactory




/* end of FideCommandFactory.java */

