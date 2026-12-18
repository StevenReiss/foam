/********************************************************************************/
/*                                                                              */
/*              FideProjectManager.java                                         */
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
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import edu.brown.cs.foam.foam.FoamException;
import edu.brown.cs.foam.foam.FoamProjectManager;
import edu.brown.cs.ivy.file.IvyFile;
import edu.brown.cs.ivy.file.IvyLog;

class FideProjectManager implements FoamProjectManager, FideConstants
{


/********************************************************************************/
/*                                                                              */
/*      Private Storage                                                         */
/*                                                                              */
/********************************************************************************/

private FideSystem      foam_main;
private File            project_dir;
private Properties      project_props;


/********************************************************************************/
/*                                                                              */
/*      Constructors                                                            */
/*                                                                              */
/********************************************************************************/

FideProjectManager(FideSystem sys)
{
   foam_main = sys;
   project_dir = null;
   project_props = null;
}


/********************************************************************************/
/*                                                                              */
/*      Access methods                                                          */
/*                                                                              */
/********************************************************************************/

@Override public String getCurrentProjectDirectory() throws FoamException
{
   if (project_dir == null) {
      throw new FoamException("No project set");
    }
   return project_dir.getAbsolutePath();
}

File getProjectDirectory()
{
   return project_dir;
}


@Override public String getProjectName() throws FoamException
{
   if (project_dir == null) {
      throw new FoamException("No project set");
    }
   String nm = project_props.getProperty("NAME");
   if (nm == null || nm.isBlank()) {
      nm = project_dir.getName();
    }
   return nm;
}



/********************************************************************************/
/*                                                                              */
/*      Property management methods                                             */
/*                                                                              */
/********************************************************************************/

public String getProperty(String name) 
{
   return getProperty(name,null);
}


public String getProperty(String name,String dflt)
{
   if (project_props == null) return dflt;
   
   String rslt = project_props.getProperty(name);
   if (rslt == null) rslt = dflt;
   return rslt;
}


boolean haveProject()
{
   return project_dir != null;
}



/********************************************************************************/
/*                                                                              */
/*      Set current project                                                     */
/*                                                                              */
/********************************************************************************/

@Override public void setProject(String dir) throws FoamException
{
   if (dir == null || dir.isBlank()) {
      throw new FoamException("Project directory can't be empty");
    }
   File dirf = new File(dir);
   dirf = IvyFile.getCanonical(dirf);
   if (!isProjectDirectory(dirf)) {
      throw new FoamException("Bad project directory");
    }
   setupDirectory(null,dirf,false);
   
   foam_main.noteProjectSet();
}



/********************************************************************************/
/*                                                                              */
/*      Setup a project                                                         */
/*                                                                              */
/********************************************************************************/

@Override public void createProject(String name,String dir)
   throws FoamException
{
   if (dir == null || dir.isBlank()) {
      throw new FoamException("Project directory can't be empty");
    }
   File dirf = new File(dir);
   
   setupDirectory(name,dirf,true);
   
   setProject(dir);
}


private void setupDirectory(String name,File dirf,boolean init)
   throws FoamException
{
  
   if (dirf.exists()) {
      init = false;
    }
    else if (!dirf.mkdirs()) {
      throw new FoamException("Can't create project directory " + dirf);
    }

   project_dir = dirf;
   File logd = new File(dirf,"logs");
   logd.mkdirs();
   
   for (String s : FOAM_PROJECT_DIRS) {
      String s1 = s.replace("/",File.separator);
      File f2 = new File(dirf,s1);
      if (!f2.exists() || !f2.isDirectory()) {
         if (!f2.mkdirs()) {
            throw new FoamException("Can't create project subdirectory " + f2);
          }
       }
      File f3 = new File(f2,MODIFIED_NAME);
      if (!f3.exists()) {
         try (FileWriter fw = new FileWriter(f3)) {
            fw.write(System.currentTimeMillis() + "\n");
          }
         catch (IOException e) { 
            IvyLog.logE("FIDE","Problem writing modified file",e);
          }
       }
    }
   
   File fp1 = new File(logd,"bedrock_log.log");
   Path p1 = fp1.toPath();
   String logpath = "../metadata/Eclipse/bedrock_log.log";
   logpath = logpath.replace("/",File.separator);
   Path p2 = Path.of(logpath);
   if (!fp1.exists()) {
      try {
         Files.createSymbolicLink(p1,p2);
       }
      catch (IOException e) {
         IvyLog.logE("FIDE","Problem creating bedrock log link",e);
       }
    }
   
   if (init) {
      for (String s : INITIAL_FILES) {
         String s1 = s.replace("/",File.separator);
         File f1 = new File(dirf,s1);
         if (f1.exists()) continue;
         String s2 = "initial_" + f1.getName();
         try {
            InputStream ins = getClass().getClassLoader().getResourceAsStream(s2);
            if (ins == null) {
               ins = getClass().getClassLoader().getResourceAsStream("resources/" + s2);
             }
            if (ins != null) {
               IvyFile.copyFile(ins,f1);
             }
          }
         catch (IOException e) {
            IvyLog.logE("FOAM","Problem loading system properties");
          }
       }
    }
   
   loadProperties();
   if (!project_props.containsKey("NAME")) {
      if (name == null || name.isBlank()) name = dirf.getName();
      project_props.put("NAME",name);
      saveProperties();
    }
   
   if (name != null) setupEclipse(name);
   
}



private void loadProperties() throws FoamException
{
   project_props = new Properties();
   
   File f1 = getMetadataDirectory(); 
   File f2 = new File(f1,PROPERTY_FILE);
   if (f2.exists()) {
      try (InputStream ins = new FileInputStream(f2)) {
         project_props.loadFromXML(ins);
       }
      catch (IOException e) {
         throw new FoamException("Problem reading property file",e);
       }  
    }
}


private void saveProperties() throws FoamException
{
   File f1 = getMetadataDirectory();
   File f2 = new File(f1,PROPERTY_FILE);
   try (OutputStream ots = new FileOutputStream(f2)) {
      project_props.storeToXML(ots,"Created by FOAM");
    }
   catch (IOException e) {
      IvyLog.logE("FIDE","Problem writing property file",e);
    } 
}


private boolean isProjectDirectory(File dirf)
{
   String [] check = { "metadata", "specification" };
   for (String s : check) {
      File f1 = dirf;
      for (String f : s.split("/")) {
         File f2 = new File(f1,f);
         if (!f2.exists() || !f2.isDirectory()) return false;
         f1 = f2;
       } 
    }
   return true;
}


private void setupEclipse(String project) throws FoamException
{
   File mdir = new File(project_dir,"metadata");
   File edir = new File(mdir,"Eclipse");
   edir.mkdirs();
}




/********************************************************************************/
/*                                                                              */
/*      File Hierarhcy management                                               */
/*                                                                              */
/********************************************************************************/

@Override public File getMetadataDirectory() throws FoamException
{
   return getDirectory("metadata");
}

@Override public File getResourcesDirectory() throws FoamException
{
   return getDirectory("specification/resources");
}

@Override public File getSpecificationDirectory() throws FoamException
{
   return getDirectory("specification");
}

@Override public File getDesignDirectory() throws FoamException
{
   return getDirectory("design");
}


@Override public File getTestsDirectory() throws FoamException
{
   return getDirectory("tests");
}


@Override public File getLibDirectory() throws FoamException
{
   return getDirectory("specification/lib");
}


@Override public File getScenariosDirectory() throws FoamException
{
   return getDirectory("specification/scenarios");
}


@Override public File getUIDirectory() throws FoamException
{
   return getDirectory("specification/userinterfaces");
}



private File getDirectory(String which) throws FoamException
{
   if (project_dir == null) {
      throw new FoamException("No current project");
    }
   
   which = which.replace("/",File.separator);
   
   File rslt = new File(project_dir,which);
   return rslt;
}


}       // end of class FideProjectManager




/* end of FideProjectManager.java */

